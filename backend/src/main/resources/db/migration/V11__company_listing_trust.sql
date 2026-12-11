CREATE TABLE company_listing_credits (
    listing_id UUID PRIMARY KEY REFERENCES listings (id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations (id)
);
CREATE INDEX idx_company_listing_credits_org ON company_listing_credits (organization_id);

-- Only an audited approval proves a moderated publication. If a legacy removal lacks
-- a dated audit event, its company's older approvals cannot establish a clean run.
WITH company_removals AS (
    SELECT l.organization_id, max(r.occurred_at) AS last_removal,
           bool_or(r.id IS NULL) AS undated_removal
      FROM listings l LEFT JOIN audit_log r ON r.target_id = l.id
           AND r.target_type = 'LISTING' AND r.action = 'LISTING_REMOVED'
     WHERE l.status = 'REMOVED'
     GROUP BY l.organization_id
)
INSERT INTO company_listing_credits (listing_id, organization_id)
SELECT DISTINCT l.id, l.organization_id
  FROM audit_log a JOIN listings l ON l.id = a.target_id
  JOIN organizations o ON o.id = l.organization_id
  LEFT JOIN company_removals r ON r.organization_id = o.id
 WHERE a.target_type = 'LISTING' AND a.action = 'LISTING_APPROVED'
   AND o.org_type = 'EXTERNAL_COMPANY' AND l.posted_at IS NOT NULL AND l.status <> 'REMOVED'
   AND NOT coalesce(r.undated_removal, false)
   AND (r.last_removal IS NULL OR a.occurred_at > r.last_removal);

ALTER TABLE audit_log DROP CONSTRAINT ck_audit_log_action;
ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_action CHECK (action IN (
    'ROLE_ASSIGNED', 'ROLE_REVOKED', 'ORGANIZATION_APPROVED', 'ORGANIZATION_REJECTED',
    'LISTING_APPROVED', 'LISTING_REJECTED', 'LISTING_CLEARED', 'LISTING_HIDDEN',
    'LISTING_REMOVED', 'POSTER_FLAG_CLEARED', 'ACCOUNT_SUSPENDED', 'SPONSORSHIP_ACCEPTED'
));
