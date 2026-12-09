package com.colegioconnect.listings;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.colegioconnect.audit.ReportThresholdCause;

@Service
public class ListingReportService {
    private static final int AUTO_HIDE_THRESHOLD = 3;
    private static final int POLICY_VERSION = 1;
    private final JdbcTemplate jdbc;
    private final DiscoveryFeedService discovery;
    private final ListingLifecycleService lifecycle;

    public ListingReportService(JdbcTemplate jdbc, DiscoveryFeedService discovery, ListingLifecycleService lifecycle) {
        this.jdbc = jdbc;
        this.discovery = discovery;
        this.lifecycle = lifecycle;
    }

    @Transactional
    void receive(UUID reporter, UUID listingId, String reason) {
        // Serialize intake with other reports and with the listing lifecycle.
        var locked = lifecycle.lockForReport(listingId);
        if (jdbc.queryForList("""
                SELECT id FROM users WHERE id = ? AND status = 'ACTIVE' AND email_verified FOR SHARE
                """, UUID.class, reporter).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "An active verified account is required.");
        }
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM listing_reports WHERE listing_id = ? AND reporter_user_id = ?)
                """, Boolean.class, listingId, reporter))) return;
        if (locked.isEmpty() || !discovery.isDiscoverable(listingId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing unavailable.");
        }
        List<UUID> inserted = jdbc.queryForList("""
                INSERT INTO listing_reports (listing_id, reporter_user_id, detail, status) VALUES (?, ?, ?, 'OPEN')
                ON CONFLICT (listing_id, reporter_user_id) DO NOTHING RETURNING id
                """, UUID.class, listingId, reporter, reason);
        LifecycleListing listing = locked.orElseThrow();
        if (inserted.isEmpty() || listing.publisherId().equals(reporter)) return;

        // Intake verifies the account at receipt. V8 makes these rows distinct by reporter.
        List<UUID> qualifying = jdbc.queryForList("""
                SELECT id FROM listing_reports WHERE listing_id = ? AND status = 'OPEN' AND reporter_user_id <> ?
                """, UUID.class, listingId, listing.publisherId());
        if (qualifying.size() >= AUTO_HIDE_THRESHOLD) {
            var cause = new ReportThresholdCause(inserted.getFirst(), qualifying.size(), AUTO_HIDE_THRESHOLD, POLICY_VERSION);
            UUID eventId = lifecycle.hideForReports(listing, cause);
            jdbc.update("UPDATE listing_reports SET auto_hide_event_id = ? WHERE id = ANY(?)",
                    eventId, qualifying.toArray(UUID[]::new));
        }
    }
}
