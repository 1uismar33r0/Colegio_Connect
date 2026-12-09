package com.colegioconnect.listings;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ListingReportService {
    private final JdbcTemplate jdbc;
    private final DiscoveryFeedService discovery;

    public ListingReportService(JdbcTemplate jdbc, DiscoveryFeedService discovery) {
        this.jdbc = jdbc;
        this.discovery = discovery;
    }

    @Transactional
    void receive(UUID reporter, UUID listingId, String reason) {
        // Serialize intake with other reports and with the listing lifecycle.
        jdbc.queryForList("SELECT id FROM listings WHERE id = ? FOR NO KEY UPDATE", UUID.class, listingId);
        if (jdbc.queryForList("""
                SELECT id FROM users WHERE id = ? AND status = 'ACTIVE' AND email_verified FOR SHARE
                """, UUID.class, reporter).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "An active verified account is required.");
        }
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM listing_reports WHERE listing_id = ? AND reporter_user_id = ?)
                """, Boolean.class, listingId, reporter))) return;
        if (!discovery.isDiscoverable(listingId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing unavailable.");
        }
        jdbc.update("""
                INSERT INTO listing_reports (listing_id, reporter_user_id, detail, status) VALUES (?, ?, ?, 'OPEN')
                ON CONFLICT (listing_id, reporter_user_id) DO NOTHING
                """, listingId, reporter, reason);
    }
}
