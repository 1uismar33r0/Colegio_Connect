-- Moderators create UPRM office and department records in the app (US2/US5). Creating one is an
-- administrative action, so it is audited (O3). The list keeps every action allowed by V12.
ALTER TABLE audit_log DROP CONSTRAINT ck_audit_log_action;

ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_action CHECK (action IN (
    'ROLE_ASSIGNED', 'ROLE_REVOKED', 'ORGANIZATION_APPROVED', 'ORGANIZATION_REJECTED',
    'LISTING_APPROVED', 'LISTING_REJECTED', 'LISTING_CLEARED', 'LISTING_HIDDEN',
    'LISTING_REMOVED', 'POSTER_FLAG_CLEARED', 'ACCOUNT_SUSPENDED', 'SPONSORSHIP_ACCEPTED',
    'LISTING_AUTO_HIDDEN', 'ORGANIZATION_CREATED'
));
