package com.colegioconnect.listings;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ListingPublicationPolicy {
    private static final int REQUIRED_COMPANY_APPROVALS = 3;
    private final JdbcTemplate jdbc;

    public ListingPublicationPolicy(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    boolean permitsDirectPublication(LifecycleListing listing) {
        if (listing.organizationId() == null) return false;
        String kind = jdbc.queryForObject("SELECT org_type FROM organizations WHERE id = ? FOR SHARE",
                String.class, listing.organizationId());
        boolean company = "EXTERNAL_COMPANY".equals(kind);
        if (!company && !"UPRM_DEPARTMENT".equals(kind) && !"UPRM_OFFICE".equals(kind)) return false;
        boolean unflaggedMember = jdbc.query("""
                SELECT NOT poster.listing_review_required
                  FROM users poster
                  JOIN role_assignments membership ON membership.user_id = poster.id
                 WHERE poster.id = ? AND membership.organization_id = ? AND membership.role = ?
                   FOR SHARE OF poster, membership
                """, (rs, n) -> rs.getBoolean(1), listing.publisherId(), listing.organizationId(),
                company ? "COMPANY" : "INSTITUTIONAL")
                .stream().findFirst().orElse(false);
        // A separate statement sees credits committed by the moderation transaction we waited for.
        return unflaggedMember && (!company || Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT count(*) = ? FROM (
                    SELECT 1 FROM company_listing_credits WHERE organization_id = ? LIMIT ?
                ) credits
                """, Boolean.class, REQUIRED_COMPANY_APPROVALS, listing.organizationId(), REQUIRED_COMPANY_APPROVALS)));
    }

    boolean lockCompanyForModeration(UUID organizationId) {
        return !jdbc.queryForList("""
                SELECT id FROM organizations WHERE id = ? AND org_type = 'EXTERNAL_COMPANY' FOR NO KEY UPDATE
                """, UUID.class, organizationId).isEmpty();
    }

    void creditApproval(LifecycleListing listing) {
        jdbc.update("""
                INSERT INTO company_listing_credits (organization_id, listing_id) VALUES (?, ?)
                ON CONFLICT (listing_id) DO NOTHING
                """, listing.organizationId(), listing.id());
    }

    void resetCompany(UUID companyId) {
        jdbc.update("DELETE FROM company_listing_credits WHERE organization_id = ?", companyId);
    }

    void flagForConfirmedViolation(UUID publisherId) {
        jdbc.update("UPDATE users SET listing_review_required = TRUE WHERE id = ?", publisherId);
    }
}
