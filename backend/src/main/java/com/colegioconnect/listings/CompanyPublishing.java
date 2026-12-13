package com.colegioconnect.listings;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
public class CompanyPublishing {
    public enum Category { JOB, INTERNSHIP, COOP, CAPSTONE }
    public record Draft(@NotBlank @Size(max=255) String title, @NotBlank @Size(max=4000) String summary,
                        @NotNull Category category, @NotBlank @Size(max=2000) String categoryDetail,
                        @NotNull Instant deadline, @PositiveOrZero long version) {}
    public record Entry(UUID id, String title, String summary, OpportunityType category, String categoryDetail,
                        Instant deadline, ListingStatus status, long version) {}

    private final JdbcTemplate jdbc;
    private final DashboardAccess access;
    private final ListingLifecycleService lifecycle;
    private final Clock clock;

    CompanyPublishing(JdbcTemplate jdbc, DashboardAccess access, ListingLifecycleService lifecycle, Clock clock) {
        this.jdbc = jdbc;
        this.access = access;
        this.lifecycle = lifecycle;
        this.clock = clock;
    }

    private UUID organization(UUID user, UUID selected) {
        UUID org = access.companyForDashboard(user, selected).getId();
        var membership = jdbc.queryForList("""
                SELECT r.id FROM organizations o JOIN role_assignments r ON r.organization_id=o.id
                  JOIN users u ON u.id=r.user_id
                 WHERE o.id=? AND o.org_type='EXTERNAL_COMPANY' AND o.approval_status='APPROVED'
                   AND r.role='COMPANY' AND u.id=? AND u.status='ACTIVE' AND u.email_verified
                   AND u.account_type='EXTERNAL_ORGANIZATION' FOR SHARE OF o,u,r
                """, UUID.class, org, user);
        if (membership.isEmpty()) throw new ResponseStatusException(FORBIDDEN, "Approved company membership required.");
        return org;
    }

    private Entry entry(ResultSet r, int row) throws SQLException {
        Timestamp closes = r.getTimestamp("closes_at");
        return new Entry(r.getObject("id", UUID.class), r.getString("title"), r.getString("summary"),
                OpportunityType.valueOf(r.getString("opportunity_type")), r.getString("category_detail"),
                closes == null ? null : closes.toInstant(), ListingStatus.valueOf(r.getString("status")), r.getLong("draft_version"));
    }

    public List<Entry> mine(UUID user, UUID selected) {
        UUID org = organization(user, selected);
        return jdbc.query("SELECT * FROM listings WHERE publisher_user_id=? AND organization_id=? ORDER BY created_at DESC,id DESC",
                this::entry, user, org);
    }

    private void future(Instant deadline) {
        if (deadline == null || !deadline.isAfter(clock.instant())) throw new ResponseStatusException(BAD_REQUEST, "Choose a future deadline.");
    }

    public UUID create(UUID user, UUID selected, Draft d) {
        UUID org = organization(user, selected);
        future(d.deadline());
        return jdbc.queryForObject("""
                INSERT INTO listings(publisher_user_id,organization_id,title,summary,opportunity_type,
                    category_detail,closes_at,status,trust_label)
                VALUES (?,?,?,?,?,?,?,'DRAFT','APPROVED_EXTERNAL_COMPANY') RETURNING id
                """, UUID.class, user, org, d.title().strip(), d.summary().strip(), d.category().name(),
                d.categoryDetail().strip(), Timestamp.from(d.deadline()));
    }

    Entry lock(UUID user, UUID id) {
        var entry = jdbc.query("SELECT * FROM listings WHERE id=? AND publisher_user_id=? AND organization_id IS NOT NULL AND trust_label='APPROVED_EXTERNAL_COMPANY' FOR UPDATE",
                this::entry, id, user).stream().findFirst().orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        UUID org = jdbc.queryForObject("SELECT organization_id FROM listings WHERE id=?", UUID.class, id);
        organization(user, org);
        return entry;
    }

    public void edit(UUID user, UUID id, Draft d) {
        Entry saved = lock(user,id);
        if (saved.status()!=ListingStatus.DRAFT || saved.version()!=d.version())
            throw new ResponseStatusException(CONFLICT, "Draft changed. Reload before editing.");
        future(d.deadline());
        jdbc.update("""
                UPDATE listings SET title=?,summary=?,opportunity_type=?,category_detail=?,closes_at=?,draft_version=draft_version+1
                WHERE id=?
                """, d.title().strip(),d.summary().strip(),d.category().name(),d.categoryDetail().strip(),Timestamp.from(d.deadline()),id);
    }

    public enum Action { SUBMIT, REOPEN, CLOSE, RENEW }
    public ListingStatus transition(UUID user, UUID id, Action action, Instant deadline) {
        Entry e = lock(user,id);
        return switch(action) {
            case SUBMIT -> {
                if (e.categoryDetail()==null || e.categoryDetail().isBlank() ||
                        e.category()==OpportunityType.RESEARCH_POSITION || e.category()==OpportunityType.RESEARCH_PARTICIPATION)
                    throw new ResponseStatusException(BAD_REQUEST,"Complete the company draft before submitting.");
                future(e.deadline());
                yield lifecycle.submit(user,id);
            }
            case CLOSE -> lifecycle.close(user,id);
            case REOPEN -> lifecycle.reopenDraft(user,id);
            case RENEW -> {future(deadline); yield lifecycle.renew(user,id,deadline);}
        };
    }
}
