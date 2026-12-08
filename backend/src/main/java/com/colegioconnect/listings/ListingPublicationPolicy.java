package com.colegioconnect.listings;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ListingPublicationPolicy {
    private final JdbcTemplate jdbc;

    public ListingPublicationPolicy(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Lock the persisted inputs to institutional trust before submit rechecks publisher eligibility. */
    boolean hasUnflaggedInstitutionalMembership(UUID publisherId, UUID listingId) {
        // Table 9 trusts authorized institutions. Company graduation awaits an approved threshold.
        return jdbc.query("""
                SELECT NOT poster.listing_review_required
                  FROM users poster
                  JOIN listings listing ON listing.publisher_user_id = poster.id
                  JOIN organizations org ON org.id = listing.organization_id
                  JOIN role_assignments membership ON membership.user_id = poster.id
                       AND membership.organization_id = org.id AND membership.role = 'INSTITUTIONAL'
                 WHERE poster.id = ? AND listing.id = ?
                   AND org.org_type IN ('UPRM_OFFICE', 'UPRM_DEPARTMENT')
                   FOR SHARE OF poster, membership, org
                """, (rs, n) -> rs.getBoolean(1), publisherId, listingId)
                .stream().findFirst().orElse(false);
    }

    void flagForConfirmedViolation(UUID publisherId) {
        jdbc.update("UPDATE users SET listing_review_required = TRUE WHERE id = ?", publisherId);
    }
}
