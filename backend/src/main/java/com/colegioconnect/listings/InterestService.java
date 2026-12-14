package com.colegioconnect.listings;

import static org.springframework.http.HttpStatus.*;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.colegioconnect.audit.AuditAction;
import com.colegioconnect.audit.AuditService;
import com.colegioconnect.audit.AuditTargetType;
import com.colegioconnect.notifications.InterestReceived;
import com.colegioconnect.security.AuthorizationPolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InterestService {
    @Schema(requiredProperties={"id","name"})
    public record Sponsor(UUID id, String name) {}

    @Schema(requiredProperties={"id","company","support","status","submittedAt"})
    public record InterestReceipt(UUID id, String company, @Schema(nullable=true) String project,
                                  String support, String status, Instant submittedAt) {}

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final DashboardAccess access;
    private final AuthorizationPolicy authorization;
    private final ListingLifecycleService lifecycle;
    private final DiscoveryFeedService feed;
    private final Clock clock;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    InterestService(JdbcTemplate jdbc, NamedParameterJdbcTemplate named, DashboardAccess access,
                    AuthorizationPolicy authorization, ListingLifecycleService lifecycle, DiscoveryFeedService feed,
                    Clock clock, AuditService audit, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.named = named;
        this.access = access;
        this.authorization = authorization;
        this.lifecycle = lifecycle;
        this.feed = feed;
        this.clock = clock;
        this.audit = audit;
        this.events = events;
    }

    private static final String COMPANIES = """
            SELECT o.id, o.name FROM organizations o
              JOIN role_assignments r ON r.organization_id=o.id
              JOIN users u ON u.id=r.user_id
             WHERE u.id=? AND u.status='ACTIVE' AND u.email_verified AND u.account_type='EXTERNAL_ORGANIZATION'
               AND r.role='COMPANY' AND o.org_type='EXTERNAL_COMPANY' AND o.approval_status='APPROVED'
            """;

    public List<Sponsor> sponsors(UUID actor) {
        var eligible = jdbc.query(COMPANIES + " ORDER BY o.name, o.id",
                (r,n) -> new Sponsor(r.getObject(1,UUID.class),r.getString(2)), actor);
        if (eligible.isEmpty()) throw new ResponseStatusException(FORBIDDEN, "Approved company membership required.");
        return eligible;
    }

    @Transactional
    public UUID send(UUID actor, UUID org, UUID project, String support) {
        access.requireApprovedCompany(actor, org);
        String offer = TeamPublishing.publicText(support);
        var listing = lifecycle.lockForDecision(project).orElseThrow(InterestService::unavailable);
        if (listing.source() != TrustLabel.VERIFIED_STUDENT_PROJECT) throw unavailable();

        // Serialize the quota across representatives and recheck eligibility after waiting.
        if (jdbc.queryForList(COMPANIES + " AND o.id=? FOR NO KEY UPDATE OF o FOR SHARE OF u,r", actor, org).isEmpty())
            throw new ResponseStatusException(FORBIDDEN, "Approved company membership required.");
        if (jdbc.queryForList("""
                SELECT u.id FROM users u JOIN role_assignments r ON r.user_id=u.id
                 WHERE u.id=? AND r.role='STUDENT' FOR SHARE OF u,r
                """, UUID.class, listing.publisherId()).isEmpty() || !feed.isDiscoverable(project)) throw unavailable();

        Instant now = clock.instant();
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM interest_requests WHERE listing_id=? AND organization_id=?)
                """, Boolean.class, project, org)))
            throw new ResponseStatusException(CONFLICT, "Your company already sent interest for this project.");
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT count(*) >= 20 OR count(*) FILTER (WHERE submitted_at > ?) >= 5
                  FROM interest_requests WHERE organization_id=? AND submitted_at > ?
                """, Boolean.class, Timestamp.from(now.minus(1, ChronoUnit.HOURS)), org,
                Timestamp.from(now.minus(1, ChronoUnit.DAYS)))))
            throw new ResponseStatusException(TOO_MANY_REQUESTS, "Company limit reached. Try again later.");

        UUID id = jdbc.queryForObject("""
                INSERT INTO interest_requests(listing_id,organization_id,submitted_by,support,submitted_at)
                VALUES (?,?,?,?,?) RETURNING id
                """, UUID.class, project, org, actor, offer, Timestamp.from(now));
        audit.record(actor, AuditAction.INTEREST_SENT, AuditTargetType.SPONSORSHIP_REQUEST, id);
        var recipients = jdbc.queryForList("""
                SELECT u.email FROM users u
                 WHERE u.account_type='UPRM_MEMBER' AND u.status='ACTIVE' AND u.email_verified
                   AND EXISTS (SELECT 1 FROM role_assignments r WHERE r.user_id=u.id
                                AND r.role='STUDENT' AND r.organization_id IS NULL)
                   AND (u.id=? OR EXISTS (SELECT 1 FROM capstone_team_members m
                                          WHERE m.team_id=? AND m.user_id=u.id AND m.alias IS NOT NULL))
                """, String.class, listing.publisherId(), listing.teamId());
        for (String email : recipients) events.publishEvent(new InterestReceived(email));
        return id;
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(NOT_FOUND, "Student project unavailable.");
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public List<InterestReceipt> sent(UUID actor, UUID org, int page) {
        access.requireApprovedCompany(actor, org);
        return receipts("i.organization_id=:scope", org, page);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public List<InterestReceipt> incoming(UUID actor, int page) {
        if (!authorization.canActAsStudent(actor)) throw new ResponseStatusException(FORBIDDEN);
        return receipts("""
                (t.owner_user_id=:scope OR EXISTS (SELECT 1 FROM capstone_team_members m
                  WHERE m.team_id=t.id AND m.user_id=:scope AND m.alias IS NOT NULL))
                """, actor, page);
    }

    // Keep the request history, but never return a cached title after a listing loses eligibility.
    private List<InterestReceipt> receipts(String scope, UUID id, int page) {
        if (page < 0 || page > 10000) throw new ResponseStatusException(BAD_REQUEST, "Invalid page.");
        String sql = """
                SELECT i.id, o.name, visible.title, i.support, i.status, i.submitted_at
                  FROM interest_requests i JOIN organizations o ON o.id=i.organization_id
                  JOIN listings p ON p.id=i.listing_id JOIN capstone_teams t ON t.id=p.capstone_team_id
                  LEFT JOIN (SELECT l.id, l.title
                """ + DiscoveryFeedService.DISCOVERABLE + ") visible ON visible.id=p.id WHERE " + scope
                + " ORDER BY i.submitted_at DESC, i.id DESC LIMIT 20 OFFSET :offset";
        return named.query(sql, Map.of("scope",id,"offset",page*20,"now",Timestamp.from(clock.instant())),
                (r,n) -> new InterestReceipt(r.getObject(1,UUID.class), r.getString(2), r.getString(3),
                        r.getString(4), r.getString(5), r.getTimestamp(6).toInstant()));
    }
}
