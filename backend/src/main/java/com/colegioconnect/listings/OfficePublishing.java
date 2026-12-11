package com.colegioconnect.listings;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Drafts and publishing for UPRM offices and departments (#18, #20).
 * Same flow as CompanyPublishing, but offices can use all six categories
 * and their listings carry the VERIFIED_UPRM_INSTITUTION label.
 * A research-participation listing can link to an external form (Google Forms, Qualtrics).
 */
@Service
@Transactional
public class OfficePublishing {
    public record OfficeDraft(@NotBlank @Size(max=255) String title, @NotBlank @Size(max=4000) String summary,
                        @NotNull OpportunityType category, @NotBlank @Size(max=2000) String categoryDetail,
                        @NotNull Instant deadline, @PositiveOrZero long version,
                        @Size(max=500) String externalFormUrl) {}
    public record OfficeEntry(UUID id, String title, String summary, OpportunityType category, String categoryDetail,
                        Instant deadline, ListingStatus status, long version, String externalFormUrl) {}
    public enum Action { SUBMIT, REOPEN, CLOSE, RENEW }

    private final JdbcTemplate jdbc;
    private final DashboardAccess access;
    private final ListingLifecycleService lifecycle;
    private final Clock clock;

    OfficePublishing(JdbcTemplate jdbc, DashboardAccess access, ListingLifecycleService lifecycle, Clock clock) {
        this.jdbc = jdbc;
        this.access = access;
        this.lifecycle = lifecycle;
        this.clock = clock;
    }

    /** Picks the user's office (or the selected one) and checks the INSTITUTIONAL role in it. */
    private UUID office(UUID user, UUID selected) {
        UUID org = access.resolveOfficeId(user, selected);
        access.requireOffice(user, org);
        return org;
    }

    private void lockOfficeMembership(UUID user, UUID org) {
        var grants = jdbc.queryForList("""
                SELECT r.id FROM organizations o
                  JOIN role_assignments r ON r.organization_id=o.id
                  JOIN users u ON u.id=r.user_id
                 WHERE o.id=? AND o.org_type IN ('UPRM_OFFICE','UPRM_DEPARTMENT')
                   AND r.role='INSTITUTIONAL' AND u.id=? AND u.status='ACTIVE'
                   AND u.email_verified AND u.account_type='UPRM_MEMBER'
                 FOR SHARE OF o,u,r
                """, UUID.class, org, user);
        if (grants.isEmpty()) throw new ResponseStatusException(FORBIDDEN, "Current office membership required.");
    }

    private OfficeEntry entry(ResultSet r, int row) throws SQLException {
        Timestamp closes = r.getTimestamp("closes_at");
        return new OfficeEntry(r.getObject("id", UUID.class), r.getString("title"), r.getString("summary"),
                OpportunityType.valueOf(r.getString("opportunity_type")), r.getString("category_detail"),
                closes == null ? null : closes.toInstant(), ListingStatus.valueOf(r.getString("status")),
                r.getLong("draft_version"), r.getString("external_form_url"));
    }

    /** Optional link, only for research participation, and only https. Returns null when empty. */
    private String formUrl(OfficeDraft d) {
        String url = d.externalFormUrl() == null ? "" : d.externalFormUrl().strip();
        if (url.isEmpty()) return null;
        if (d.category() != OpportunityType.RESEARCH_PARTICIPATION)
            throw new ResponseStatusException(BAD_REQUEST, "Only research participation listings can link to an external form.");
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) throw new IllegalArgumentException();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(BAD_REQUEST, "The external form link must be a full https:// address.");
        }
        return "https" + url.substring("https".length());
    }

    private void future(Instant deadline) {
        if (deadline == null || !deadline.isAfter(clock.instant()))
            throw new ResponseStatusException(BAD_REQUEST, "Choose a future deadline.");
    }

    public List<OfficeEntry> mine(UUID user, UUID selected) {
        UUID org = office(user, selected);
        return jdbc.query("""
                SELECT * FROM listings WHERE publisher_user_id=? AND organization_id=?
                   AND trust_label='VERIFIED_UPRM_INSTITUTION' ORDER BY created_at DESC, id DESC
                """, this::entry, user, org);
    }

    public UUID create(UUID user, UUID selected, OfficeDraft d) {
        UUID org = access.resolveOfficeId(user, selected);
        lockOfficeMembership(user, org);
        future(d.deadline());
        String form = formUrl(d);
        return jdbc.queryForObject("""
                INSERT INTO listings(publisher_user_id,organization_id,title,summary,opportunity_type,
                    category_detail,closes_at,external_form_url,status,trust_label)
                VALUES (?,?,?,?,?,?,?,?,'DRAFT','VERIFIED_UPRM_INSTITUTION') RETURNING id
                """, UUID.class, user, org, d.title().strip(), d.summary().strip(), d.category().name(),
                d.categoryDetail().strip(), Timestamp.from(d.deadline()), form);
    }

    /** Locks the listing first (lock order: listing row, then account and role rows). Only the original poster. */
    private OfficeEntry lock(UUID user, UUID id) {
        var rows = jdbc.queryForList("""
                SELECT organization_id FROM listings WHERE id=? AND publisher_user_id=?
                   AND trust_label='VERIFIED_UPRM_INSTITUTION' FOR UPDATE
                """, UUID.class, id, user);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        lockOfficeMembership(user, rows.getFirst());
        return jdbc.queryForObject("SELECT * FROM listings WHERE id=?", this::entry, id);
    }

    public void edit(UUID user, UUID id, OfficeDraft d) {
        OfficeEntry saved = lock(user, id);
        if (saved.status() != ListingStatus.DRAFT || saved.version() != d.version())
            throw new ResponseStatusException(CONFLICT, "Draft changed. Reload before editing.");
        future(d.deadline());
        String form = formUrl(d);
        jdbc.update("""
                UPDATE listings SET title=?,summary=?,opportunity_type=?,category_detail=?,closes_at=?,
                    external_form_url=?,draft_version=draft_version+1
                WHERE id=?
                """, d.title().strip(), d.summary().strip(), d.category().name(), d.categoryDetail().strip(),
                Timestamp.from(d.deadline()), form, id);
    }

    public ListingStatus transition(UUID user, UUID id, Action action, Instant deadline) {
        OfficeEntry e = lock(user, id);
        return switch (action) {
            case SUBMIT -> {
                if (e.categoryDetail() == null || e.categoryDetail().isBlank())
                    throw new ResponseStatusException(BAD_REQUEST, "Complete the draft before submitting.");
                future(e.deadline());
                yield lifecycle.submit(user, id);
            }
            case CLOSE -> lifecycle.close(user, id);
            case REOPEN -> lifecycle.reopenDraft(user, id);
            case RENEW -> { future(deadline); yield lifecycle.renew(user, id, deadline); }
        };
    }
}
