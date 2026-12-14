package com.colegioconnect.listings;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Saved listings for verified students (#23, US7, I4). Saving uses the discovery eligibility
 * rule, so only a listing the feed would show can be saved, and anything else is the same 404
 * as the detail endpoint. Every query is scoped to the caller's own user ID.
 */
@Service
public class SavedListingService {

    private final NamedParameterJdbcTemplate jdbc;
    private final DiscoveryFeedService discovery;

    public SavedListingService(NamedParameterJdbcTemplate jdbc, DiscoveryFeedService discovery) {
        this.jdbc = jdbc;
        this.discovery = discovery;
    }

    /** Idempotent: saving an already saved, still discoverable listing succeeds. */
    @Transactional
    public void save(UUID userId, UUID listingId) {
        // Eligibility and the insert are one statement, so a listing that closes or is hidden
        // concurrently is either saved while it was still visible or not saved at all.
        int inserted = jdbc.update("INSERT INTO saved_listings (user_id, listing_id) "
                        + "SELECT :userId, l.id " + DiscoveryFeedService.DISCOVERABLE
                        + " AND l.id = :id ON CONFLICT DO NOTHING",
                discovery.nowParameter().addValue("userId", userId).addValue("id", listingId));
        if (inserted == 0 && !discovery.isDiscoverable(listingId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found.");
        }
    }

    /**
     * Idempotent, and allowed whatever the listing's current state, so a student can always
     * clear a saved listing that has closed or been removed.
     */
    @Transactional
    public void unsave(UUID userId, UUID listingId) {
        jdbc.update("DELETE FROM saved_listings WHERE user_id = :userId AND listing_id = :id",
                owned(userId, listingId));
    }

    @Transactional(readOnly = true)
    public boolean isSaved(UUID userId, UUID listingId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM saved_listings "
                        + "WHERE user_id = :userId AND listing_id = :id)",
                owned(userId, listingId), Boolean.class));
    }

    private static MapSqlParameterSource owned(UUID userId, UUID listingId) {
        return new MapSqlParameterSource("userId", userId).addValue("id", listingId);
    }

    /** Newest save first. Unavailable listings are returned without any listing content. */
    @Transactional(readOnly = true)
    public List<SavedListing> list(UUID userId, int page, int size) {
        if (page < 0 || page > 10_000 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page must be between 0 and 10000; size must be between 1 and 100");
        }
        String sql = "SELECT s.listing_id, s.saved_at, d.* FROM saved_listings s "
                + "LEFT JOIN LATERAL (" + DiscoveryFeedService.PUBLIC_COLUMNS
                + DiscoveryFeedService.DISCOVERABLE + " AND l.id = s.listing_id) d ON TRUE "
                + "WHERE s.user_id = :userId "
                + "ORDER BY s.saved_at DESC, s.listing_id DESC LIMIT :size OFFSET :offset";
        return jdbc.query(sql, discovery.nowParameter().addValue("userId", userId)
                        .addValue("size", size).addValue("offset", (long) page * size),
                (rs, rowNumber) -> {
                    boolean available = rs.getObject("id") != null;
                    return new SavedListing(rs.getObject("listing_id", UUID.class),
                            rs.getObject("saved_at", OffsetDateTime.class).toInstant(),
                            available, available ? DiscoveryFeedService.feedItem(rs) : null);
                });
    }
}
