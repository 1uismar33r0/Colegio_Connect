package com.colegioconnect.listings;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;
import com.colegioconnect.notifications.ApplicationNotice;

@Service
@Transactional
public class ApplicationService {
    public enum Area { ENGINEERING, SCIENCE, BUSINESS, HUMANITIES, AGRICULTURE, OTHER }
    public enum Level { UNDERGRADUATE, GRADUATE }
    public record Fields(Area studyArea, Level studyLevel) {}
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record Receipt(UUID id, UUID listingId, String title, String organization, String status,
                          String studyArea, String studyLevel, String introduction,
                          String companyEmail, String studentEmail, Instant submittedAt) {}
    public enum Decision { ACCEPT, DECLINE }

    private final JdbcTemplate jdbc;
    private final DiscoveryFeedService discovery;
    private final CompanyPublishing publishing;
    private final OfficePublishing offices;
    private final ApplicationEventPublisher events;

    public ApplicationService(JdbcTemplate jdbc, DiscoveryFeedService discovery, CompanyPublishing publishing,
                              OfficePublishing offices, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.discovery = discovery;
        this.publishing = publishing;
        this.offices = offices;
        this.events = events;
    }

    /**
     * Locks the listing and checks that {@code owner} is its original poster with a current publisher role:
     * an approved company member for company listings, an office member for office listings (#33).
     * Student-project listings never take applications.
     */
    private void lockPublisher(UUID owner, UUID listing) {
        String source = jdbc.queryForList("SELECT trust_label FROM listings WHERE id=? AND organization_id IS NOT NULL",
                String.class, listing).stream().findFirst().orElseThrow(this::missing);
        lockPublisher(owner, listing, TrustLabel.valueOf(source));
    }

    private void lockPublisher(UUID owner, UUID listing, TrustLabel source) {
        switch (source) {
            case APPROVED_EXTERNAL_COMPANY -> publishing.lock(owner, listing);
            case VERIFIED_UPRM_INSTITUTION -> offices.lock(owner, listing);
            default -> throw missing();
        }
    }

    private static final String STUDENT = """
            SELECT u.email FROM users u JOIN role_assignments r ON r.user_id=u.id
            WHERE u.id=? AND u.email_verified AND u.status='ACTIVE' AND u.account_type='UPRM_MEMBER'
              AND r.role='STUDENT' AND r.organization_id IS NULL FOR SHARE OF u,r
            """;

    private String student(UUID user) {
        return jdbc.queryForList(STUDENT, String.class,user).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(FORBIDDEN));
    }

    public Fields profile(UUID user) {
        student(user);
        return jdbc.query("SELECT study_area,study_level FROM student_application_profiles WHERE user_id=?",
                (r,n) -> new Fields(r.getString(1)==null?null:Area.valueOf(r.getString(1)),
                        r.getString(2)==null?null:Level.valueOf(r.getString(2))), user)
                .stream().findFirst().orElse(new Fields(null,null));
    }

    public void saveProfile(UUID user, Fields fields) {
        student(user);
        jdbc.update("""
                INSERT INTO student_application_profiles VALUES (?,?,?) ON CONFLICT(user_id)
                DO UPDATE SET study_area=excluded.study_area,study_level=excluded.study_level
                """,user, name(fields.studyArea()), name(fields.studyLevel()));
    }

    private String name(Enum<?> value) { return value==null ? null : value.name(); }

    public UUID apply(UUID user, UUID listing, Fields selected) {
        // Serialize with publisher edits, lifecycle transitions and concurrent retries.
        var owner = jdbc.queryForList("""
                SELECT publisher_user_id FROM listings WHERE id=? AND organization_id IS NOT NULL
                AND trust_label IN ('APPROVED_EXTERNAL_COMPANY','VERIFIED_UPRM_INSTITUTION') FOR UPDATE
                """,UUID.class,listing).stream().findFirst().orElseThrow(this::missing);
        student(user);
        var existing = jdbc.queryForList("SELECT id FROM listing_responses WHERE listing_id=? AND user_id=?",UUID.class,listing,user);
        if (!existing.isEmpty()) return existing.getFirst();
        lockPublisher(owner,listing);
        if (owner.equals(user) || !discovery.isDiscoverable(listing)) throw missing();
        Fields current = profile(user);
        if ((selected.studyArea()!=null && selected.studyArea()!=current.studyArea())
                || (selected.studyLevel()!=null && selected.studyLevel()!=current.studyLevel()))
            throw new ResponseStatusException(CONFLICT,"Profile changed. Refresh your preview.");
        UUID id = jdbc.queryForObject("""
                INSERT INTO listing_responses(listing_id,user_id,status,shared_fields,consent_version)
                VALUES (?,?,'ACTIVE',jsonb_strip_nulls(jsonb_build_object('studyArea',?::text,'studyLevel',?::text)),1)
                RETURNING id
                """,UUID.class,listing,user,name(selected.studyArea()),name(selected.studyLevel()));
        notifyUser(owner);
        return id;
    }

    // Project an allowlist even for historical snapshots. Never serialize a User or raw shared_fields.
    private static final String PROJECTION = """
            SELECT r.id,r.listing_id,l.title,o.name,r.status,CASE WHEN r.consent_version=1 THEN r.shared_fields->>'studyArea' END AS area,
                   CASE WHEN r.consent_version=1 THEN r.shared_fields->>'studyLevel' END AS level,r.submitted_at,
                   COALESCE(i.decision,CASE WHEN i.response_id IS NULL THEN 'NONE' ELSE 'REQUESTED' END) AS introduction,
                   CASE WHEN consent.visible THEN i.offered_email END AS company_email,
                   CASE WHEN consent.visible THEN i.accepted_email END AS student_email
            FROM listing_responses r JOIN listings l ON l.id=r.listing_id JOIN organizations o ON o.id=l.organization_id
            LEFT JOIN application_introductions i ON i.response_id=r.id
            CROSS JOIN LATERAL (SELECT i.decision='ACCEPTED' AND r.status='ACTIVE'
                AND i.requested_by=l.publisher_user_id
                AND ((o.org_type='EXTERNAL_COMPANY' AND o.approval_status='APPROVED'
                      AND EXISTS (SELECT 1 FROM users u JOIN role_assignments a ON a.user_id=u.id
                         WHERE u.id=i.requested_by AND u.account_type='EXTERNAL_ORGANIZATION' AND u.status='ACTIVE'
                         AND u.email_verified AND a.role='COMPANY' AND a.organization_id=o.id))
                  OR (o.org_type IN ('UPRM_OFFICE','UPRM_DEPARTMENT')
                      AND EXISTS (SELECT 1 FROM users u JOIN role_assignments a ON a.user_id=u.id
                         WHERE u.id=i.requested_by AND u.account_type='UPRM_MEMBER' AND u.status='ACTIVE'
                         AND u.email_verified AND a.role='INSTITUTIONAL' AND a.organization_id=o.id)))
                AND EXISTS (SELECT 1 FROM users u JOIN role_assignments a ON a.user_id=u.id
                   WHERE u.id=r.user_id AND u.account_type='UPRM_MEMBER' AND u.status='ACTIVE'
                   AND u.email_verified AND a.role='STUDENT' AND a.organization_id IS NULL) AS visible) consent
            """;
    private List<Receipt> read(String filter,Object... args) {
        return jdbc.query(PROJECTION + " WHERE " + filter + " ORDER BY r.submitted_at DESC,r.id DESC",
                (r,n)->new Receipt(r.getObject("id",UUID.class),r.getObject("listing_id",UUID.class),r.getString("title"),
                        r.getString("name"),r.getString("status"),r.getString("area"),r.getString("level"),
                        r.getString("introduction"),r.getString("company_email"),r.getString("student_email"),
                        r.getTimestamp("submitted_at").toInstant()),args);
    }

    public List<Receipt> mine(UUID user) {
        student(user);
        return read("r.user_id=?",user);
    }

    public List<Receipt> applicants(UUID owner, UUID listing, TrustLabel source) {
        lockPublisher(owner, listing, source);
        return read("r.consent_version=1 AND r.listing_id=? AND r.status='ACTIVE'",listing);
    }

    public Receipt applicant(UUID owner, UUID listing, UUID id, TrustLabel source) {
        lockPublisher(owner, listing, source);
        var result=read("r.consent_version=1 AND r.listing_id=? AND r.id=? AND r.status='ACTIVE'",listing,id).stream()
                .findFirst().orElseThrow(this::missing);
        jdbc.update("UPDATE listing_responses SET seen_at=coalesce(seen_at,CURRENT_TIMESTAMP) WHERE id=?",id);
        return result;
    }

    public void request(UUID owner,UUID listing,UUID id,String confirmedEmail, TrustLabel source) {
        lockPublisher(owner, listing, source);
        UUID studentId=jdbc.queryForList("""
                SELECT user_id FROM listing_responses WHERE id=? AND listing_id=? AND consent_version=1
                AND status='ACTIVE' FOR UPDATE
                """, UUID.class,id,listing).stream().findFirst().orElseThrow(this::missing);
        student(studentId);
        String email=email(owner);
        if(!email.equals(confirmedEmail)) throw new ResponseStatusException(CONFLICT,"Refresh your contact preview.");
        int inserted=jdbc.update("""
                INSERT INTO application_introductions(response_id,requested_by,offered_email) VALUES (?,?,?)
                ON CONFLICT(response_id) DO NOTHING
                """,id,owner,email);
        if(inserted==1) notifyUser(studentId);
    }

    public void decide(UUID user,UUID id,Decision decision,String confirmedEmail) {
        var listings=jdbc.queryForList("SELECT listing_id FROM listing_responses WHERE id=? AND user_id=? AND consent_version=1",
                UUID.class,id,user);
        if(listings.isEmpty()) throw missing();
        UUID listing=listings.getFirst();
        UUID owner=jdbc.queryForObject("SELECT publisher_user_id FROM listings WHERE id=?",UUID.class,listing);
        lockPublisher(owner,listing);
        String address=student(user);
        if(decision==Decision.ACCEPT && !address.equals(confirmedEmail))
            throw new ResponseStatusException(CONFLICT,"Refresh your contact preview.");
        lockActive(user,id);
        String state=decision==Decision.ACCEPT?"ACCEPTED":"DECLINED";
        int updated=jdbc.update("""
                UPDATE application_introductions SET decision=?,decided_at=CURRENT_TIMESTAMP,accepted_email=?
                WHERE response_id=? AND requested_by=? AND decision IS NULL
                """,state,decision==Decision.ACCEPT?address:null,id,owner);
        if(updated!=1) throw new ResponseStatusException(CONFLICT,"No pending request.");
        notifyUser(owner);
    }

    public void withdraw(UUID user,UUID id) {
        student(user);
        lockActive(user,id);
        jdbc.update("UPDATE listing_responses SET status='WITHDRAWN' WHERE id=?",id);
    }

    private void lockActive(UUID user,UUID id) {
        if(jdbc.queryForList("""
                SELECT id FROM listing_responses WHERE user_id=? AND id=? AND status='ACTIVE' FOR UPDATE
                """,UUID.class,user,id).isEmpty()) throw missing();
    }

    private String email(UUID id) { return jdbc.queryForObject("SELECT email FROM users WHERE id=?",String.class,id); }
    private void notifyUser(UUID id) { events.publishEvent(new ApplicationNotice(email(id))); }
    private ResponseStatusException missing() { return new ResponseStatusException(NOT_FOUND); }
}
