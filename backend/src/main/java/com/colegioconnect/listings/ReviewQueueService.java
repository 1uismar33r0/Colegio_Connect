package com.colegioconnect.listings;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.listings.ReviewQueueResponse.*;

@Service
public class ReviewQueueService {
    private static final String QUEUE = """
            WITH queue AS (
                SELECT org.id, org.name AS submission, coalesce(u.email, org.name) AS submitted_by, NULL AS trust_label,
                       'NEW_ORGANIZATION' AS reason, review_received_at AS received_at, details.description
                  FROM organizations org
                  LEFT JOIN company_application_owners owner ON owner.organization_id = org.id
                  LEFT JOIN users u ON u.id = owner.user_id
                  LEFT JOIN company_registration_details details ON details.organization_id = org.id
                  WHERE org_type = 'EXTERNAL_COMPANY' AND approval_status = 'PENDING'
                UNION ALL
                SELECT l.id, l.title, coalesce(o.name, t.name), l.trust_label,
                       CASE WHEN reports.latest IS NOT NULL THEN 'REPORTED_LISTING'
                            WHEN l.status = 'HIDDEN' THEN 'HELD_LISTING' ELSE 'PENDING_LISTING' END,
                       coalesce(reports.latest, l.created_at), NULL
                  FROM listings l
                  LEFT JOIN organizations o ON o.id=l.organization_id
                  LEFT JOIN capstone_teams t ON t.id=l.capstone_team_id
                  LEFT JOIN (SELECT listing_id, max(received_at) AS latest FROM listing_reports
                              WHERE status='OPEN' GROUP BY listing_id) reports ON reports.listing_id=l.id
                 WHERE l.status IN ('IN_REVIEW','HIDDEN') OR reports.latest IS NOT NULL
            )
            """;
    private final NamedParameterJdbcTemplate jdbc;

    public ReviewQueueService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReviewQueueResponse find(int page, int size, boolean reportedOnly) {
        if (page < 0 || page > 10_000 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid review queue page or size.");
        }
        var stats = jdbc.queryForObject(QUEUE + """
                SELECT count(*), count(*) FILTER (WHERE reason='REPORTED_LISTING'),
                       count(*) FILTER (WHERE reason='NEW_ORGANIZATION') FROM queue
                """, Map.of(), (rs, row) -> new ReviewQueueStats(rs.getLong(1), rs.getLong(2), rs.getLong(3)));
        List<ReviewQueueItem> items = jdbc.query(QUEUE + """
                SELECT * FROM queue WHERE NOT :reportedOnly OR reason='REPORTED_LISTING'
                 ORDER BY received_at DESC NULLS LAST, id DESC LIMIT :size OFFSET :offset
                """, Map.of("size", size, "offset",(long) page * size, "reportedOnly", reportedOnly), (rs, row) -> {
                    String label = rs.getString("trust_label");
                    var received = rs.getObject("received_at", OffsetDateTime.class);
                    return new ReviewQueueItem(rs.getObject("id", UUID.class), rs.getString("submission"),
                            rs.getString("submitted_by"), label == null ? null : TrustLabel.valueOf(label).label(),
                            ReviewReason.valueOf(rs.getString("reason")), received == null ? null : received.toInstant(), rs.getString("description"));
                });
        return new ReviewQueueResponse(stats, items);
    }
}
