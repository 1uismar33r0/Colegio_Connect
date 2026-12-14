package com.colegioconnect.listings;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ModerationCaseService {
    private final JdbcTemplate jdbc;
    private final ListingLifecycleService lifecycle;

    public ModerationCaseService(JdbcTemplate jdbc, ListingLifecycleService lifecycle) {
        this.jdbc = jdbc;
        this.lifecycle = lifecycle;
    }

    @Schema(requiredProperties = {"text", "receivedAt", "contributedToHold"})
    public record ReportReason(String text, Instant receivedAt, boolean contributedToHold) {}

    @Schema(requiredProperties = {"title", "summary", "status", "publisherId", "reports", "revision"})
    public record ModerationCase(String title, String summary, ListingStatus status, UUID publisherId,
                                 @Schema(nullable = true) Instant closesAt, List<ReportReason> reports, String revision) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ModerationCase read(UUID id) {
        return load(id, HttpStatus.NOT_FOUND);
    }

    private ModerationCase load(UUID id, HttpStatus missing) {
        var reasons = jdbc.query("""
                SELECT detail, received_at, hold_event_id IS NOT NULL AS contributing FROM listing_reports
                 WHERE listing_id=? AND status='OPEN' ORDER BY received_at, id
                """, (rs, row) -> new ReportReason(rs.getString("detail"), rs.getTimestamp("received_at").toInstant(),
                        rs.getBoolean("contributing")), id);
        return jdbc.query("""
                SELECT title, CASE WHEN capstone_team_id IS NOT NULL AND category_detail IS NOT NULL
                       THEN summary || ' - Support needed: ' || category_detail ELSE summary END AS summary,
                       status, publisher_user_id, closes_at,
                       (SELECT a.id FROM audit_log a WHERE a.target_type='LISTING' AND a.target_id=l.id
                         ORDER BY a.occurred_at DESC, a.id DESC LIMIT 1) AS last_decision
                  FROM listings l WHERE id=? AND (status IN ('IN_REVIEW','HIDDEN') OR ?)
                """, (rs, row) -> {
                    var state = ListingStatus.valueOf(rs.getString("status"));
                    var deadline = rs.getTimestamp("closes_at");
                    // A new report or a full hide/clear cycle invalidates an already open review screen.
                    String revision = state + "/" + rs.getString("last_decision") + "/" + reasons.size();
                    return new ModerationCase(rs.getString("title"), rs.getString("summary"), state,
                            rs.getObject("publisher_user_id", UUID.class), deadline == null ? null : deadline.toInstant(),
                            reasons, revision);
                }, id, !reasons.isEmpty()).stream().findFirst().orElseThrow(() ->
                        new ResponseStatusException(missing, "This listing is no longer awaiting this decision."));
    }

    @Transactional
    public ListingStatus decide(UUID actor, UUID id, ListingModeration action, String revision) {
        // Serialize the reviewed report set and the lifecycle write with intake.
        lifecycle.lockForDecision(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        ModerationCase current = load(id, HttpStatus.CONFLICT);
        if (!current.revision().equals(revision)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The case changed. Review it again.");
        }
        return lifecycle.moderate(actor, id, action);
    }
}
