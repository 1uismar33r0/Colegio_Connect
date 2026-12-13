package com.colegioconnect.listings;

import static com.colegioconnect.audit.AuditAction.*;
import static com.colegioconnect.audit.AuditTargetType.*;
import static org.springframework.http.HttpStatus.*;

import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import com.colegioconnect.audit.AuditService;
import com.colegioconnect.security.AuthorizationPolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class TeamPublishing {
    public enum Access { OWNER, MEMBER, INVITED }
    public enum Command { SUBMIT, REOPEN, CLOSE }

    @Schema(requiredProperties={"id","alias"})
    public record Teammate(UUID id, String alias) {}
    @Schema(requiredProperties={"id","title","description","support","deadline","status","version"})
    public record TeamProject(UUID id, String title, String description, String support,
                              Instant deadline, ListingStatus status, long version) {}
    @Schema(requiredProperties={"id","name","access","members","projects"})
    public record StudentTeam(UUID id, String name, Access access, List<Teammate> members, List<TeamProject> projects) {}
    public record ProjectDraft(@NotBlank @Size(max=180) String title, @NotBlank @Size(max=4000) String description,
                               @NotBlank @Size(max=1200) String support, @NotNull Instant deadline,
                               @NotNull @PositiveOrZero Long version) {}

    private final JdbcTemplate jdbc;
    private final AuthorizationPolicy authorization;
    private final ListingLifecycleService lifecycle;
    private final AuditService audit;
    private final Clock clock;

    TeamPublishing(JdbcTemplate jdbc, AuthorizationPolicy authorization, ListingLifecycleService lifecycle,
                   AuditService audit, Clock clock) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.lifecycle = lifecycle;
        this.audit = audit;
        this.clock = clock;
    }

    private static ResponseStatusException denied() {
        return new ResponseStatusException(FORBIDDEN, "Student or team access required.");
    }

    private void student(UUID actor) {
        if (!authorization.canActAsStudent(actor)) throw denied();
    }

    private void owner(UUID actor, UUID team) {
        if (jdbc.queryForList("SELECT id FROM capstone_teams WHERE id=? AND owner_user_id=? FOR UPDATE",
                UUID.class, team, actor).isEmpty()) throw denied();
        student(actor);
    }

    // A guardrail for public prose. The moderator must still check indirect or disguised contact details.
    private static final Pattern CONTACT = Pattern.compile(
            "@|://|www\\.|\\b[\\p{L}0-9-]+\\.[a-z]{2,}\\b|(?:\\p{Nd}[\\s.()+-]*){7}|\\[at\\]|\\(at\\)",
            Pattern.CASE_INSENSITIVE);

    private static String publicText(String value) {
        String clean = value.strip();
        String normalized = Normalizer.normalize(clean, Normalizer.Form.NFKC);
        if (clean.isBlank() || CONTACT.matcher(normalized).find() || clean.matches("(?s).*\\p{Cf}.*")) {
            throw new ResponseStatusException(BAD_REQUEST, "Use plain text without email, links, handles or phone numbers.");
        }
        return clean;
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public List<StudentTeam> mine(UUID actor) {
        student(actor);
        record Row(UUID id, String name, Access access) {}
        var teams = jdbc.query("""
                SELECT t.id,t.name,CASE WHEN t.owner_user_id=? THEN 'OWNER'
                       WHEN m.alias IS NULL THEN 'INVITED' ELSE 'MEMBER' END
                  FROM capstone_teams t LEFT JOIN capstone_team_members m ON m.team_id=t.id AND m.user_id=?
                 WHERE t.owner_user_id=? OR m.id IS NOT NULL ORDER BY t.id DESC
                """, (r,n) -> new Row(r.getObject(1, UUID.class),r.getString(2),Access.valueOf(r.getString(3))),
                actor, actor, actor);
        return teams.stream().map(row -> {
            if (row.access() == Access.INVITED)
                return new StudentTeam(row.id(), row.name(), row.access(), List.of(), List.of());
            var members = jdbc.query("""
                    SELECT id,alias FROM capstone_team_members WHERE team_id=? AND alias IS NOT NULL ORDER BY id
                    """, (r,n) -> new Teammate(r.getObject(1, UUID.class),r.getString(2)), row.id());
            var projects = jdbc.query("""
                    SELECT l.id,l.title,l.summary,l.category_detail,l.closes_at,l.status,l.draft_version
                      FROM listings l JOIN capstone_teams t ON t.id=l.capstone_team_id
                     WHERE t.id=? AND l.publisher_user_id=t.owner_user_id ORDER BY l.id DESC
                    """, (r,n) -> new TeamProject(r.getObject(1, UUID.class),r.getString(2),r.getString(3),
                    r.getString(4),r.getTimestamp(5) == null ? null :
                    r.getTimestamp(5).toInstant(),ListingStatus.valueOf(r.getString(6)),r.getLong(7)), row.id());
            return new StudentTeam(row.id(), row.name(), row.access(), members, projects);
        }).toList();
    }

    public UUID create(UUID actor, String name) {
        student(actor);
        var team = jdbc.queryForObject("INSERT INTO capstone_teams(name,owner_user_id) VALUES (?,?) RETURNING id",
                UUID.class, publicText(name), actor);
        audit.record(actor, TEAM_CREATED, TEAM, team);
        return team;
    }

    public void invite(UUID actor, UUID team, String email) {
        owner(actor, team);
        // Uniform response and no pending roster to avoid revealing registered addresses.
        jdbc.update("""
                INSERT INTO capstone_team_members(team_id,user_id)
                SELECT ?,u.id FROM users u JOIN role_assignments r ON r.user_id=u.id
                 WHERE u.email=? AND u.id<>? AND u.account_type='UPRM_MEMBER' AND u.email_verified
                   AND u.status='ACTIVE' AND r.role='STUDENT' AND r.organization_id IS NULL
                ON CONFLICT DO NOTHING
                """, team, email.strip().toLowerCase(Locale.ROOT), actor);
        audit.record(actor, TEAM_INVITE_REQUESTED, TEAM, team);
    }

    public void withdraw(UUID actor, UUID team, String email) {
        owner(actor, team);
        jdbc.update("""
                DELETE FROM capstone_team_members WHERE team_id=? AND alias IS NULL
                  AND user_id=(SELECT id FROM users WHERE email=?)
                """, team, email.strip().toLowerCase(Locale.ROOT));
        audit.record(actor, TEAM_INVITE_WITHDRAWN, TEAM, team);
    }

    public void accept(UUID actor, UUID team, String alias) {
        student(actor);
        if (jdbc.update("""
                UPDATE capstone_team_members SET alias=? WHERE team_id=? AND user_id=? AND alias IS NULL
                """, publicText(alias), team, actor) != 1) throw denied();
        audit.record(actor, TEAM_JOINED, TEAM, team);
    }

    public void leave(UUID actor, UUID team) {
        student(actor);
        if (jdbc.update("DELETE FROM capstone_team_members WHERE team_id=? AND user_id=?", team, actor) != 1)
            throw denied();
        audit.record(actor, TEAM_LEFT, TEAM, team);
    }

    public void remove(UUID actor, UUID team, UUID membership) {
        owner(actor, team);
        if (jdbc.update("DELETE FROM capstone_team_members WHERE team_id=? AND id=? AND alias IS NOT NULL",
                team, membership) != 1) throw denied();
        audit.record(actor, TEAM_MEMBER_REMOVED, TEAM, team);
    }

    private void lockProject(UUID actor, UUID team, UUID id, long version) {
        Long current = jdbc.query("""
                SELECT draft_version FROM listings WHERE id=? AND capstone_team_id=? AND publisher_user_id=? FOR UPDATE
                """, (r,n) -> r.getLong(1), id, team, actor).stream().findFirst().orElseThrow(TeamPublishing::denied);
        if (current != version) throw new ResponseStatusException(CONFLICT, "Project changed. Refresh before continuing.");
    }

    public UUID save(UUID actor, UUID team, UUID id, ProjectDraft draft) {
        owner(actor, team);
        String title = publicText(draft.title());
        String summary = publicText(draft.description());
        String support = publicText(draft.support());
        if (!draft.deadline().isAfter(clock.instant()))
            throw new ResponseStatusException(BAD_REQUEST, "Choose a future deadline.");
        Timestamp deadline = Timestamp.from(draft.deadline());
        if (id == null) {
            id = jdbc.queryForObject("""
                    INSERT INTO listings(publisher_user_id,capstone_team_id,title,summary,category_detail,closes_at,
                                         opportunity_type,trust_label,status)
                    VALUES (?,?,?,?,?,?,'CAPSTONE','VERIFIED_STUDENT_PROJECT','DRAFT') RETURNING id
                    """, UUID.class, actor, team, title, summary, support, deadline);
            audit.record(actor, PROJECT_CREATED, LISTING, id);
        } else {
            lockProject(actor, team, id, draft.version());
            if (jdbc.update("""
                    UPDATE listings SET title=?,summary=?,category_detail=?,closes_at=?,draft_version=draft_version+1
                     WHERE id=? AND status='DRAFT'
                    """, title, summary, support, deadline, id) != 1)
                throw new ResponseStatusException(CONFLICT, "Only drafts can be edited.");
            audit.record(actor, PROJECT_EDITED, LISTING, id);
        }
        return id;
    }

    public void transition(UUID actor, UUID team, UUID id, Command action, long version) {
        owner(actor, team);
        lockProject(actor, team, id, version);
        switch (action) {
            case SUBMIT -> {
                if (jdbc.queryForList("""
                        SELECT id FROM listings WHERE id=? AND closes_at>? AND length(trim(category_detail))>0
                        """, UUID.class, id, Timestamp.from(clock.instant())).isEmpty())
                    throw new ResponseStatusException(CONFLICT, "Update the support request and deadline first.");
                lifecycle.submit(actor, id);
                audit.record(actor, PROJECT_SUBMITTED, LISTING, id);
            }
            case REOPEN -> {
                lifecycle.reopenDraft(actor, id);
                audit.record(actor, PROJECT_REOPENED, LISTING, id);
            }
            case CLOSE -> {
                lifecycle.close(actor, id);
                audit.record(actor, PROJECT_CLOSED, LISTING, id);
            }
        }
    }
}
