ALTER TABLE audit_log
    ALTER COLUMN actor_id DROP NOT NULL,
    ADD COLUMN actor_kind VARCHAR(10) NOT NULL DEFAULT 'USER',
    ADD COLUMN triggering_report_id UUID,
    ADD COLUMN qualifying_count INTEGER,
    ADD COLUMN report_threshold INTEGER,
    ADD COLUMN policy_version INTEGER,
    DROP CONSTRAINT ck_audit_log_action;

ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_action CHECK (action IN (
    'ROLE_ASSIGNED', 'ROLE_REVOKED', 'ORGANIZATION_APPROVED', 'ORGANIZATION_REJECTED',
    'LISTING_APPROVED', 'LISTING_REJECTED', 'LISTING_CLEARED', 'LISTING_HIDDEN',
    'LISTING_REMOVED', 'POSTER_FLAG_CLEARED', 'ACCOUNT_SUSPENDED', 'SPONSORSHIP_ACCEPTED',
    'LISTING_AUTO_HIDDEN'
));

ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_attribution CHECK (
    (actor_kind = 'USER' AND actor_id IS NOT NULL AND action <> 'LISTING_AUTO_HIDDEN'
     AND num_nonnulls(triggering_report_id, qualifying_count, report_threshold, policy_version) = 0)
    OR
    (actor_kind = 'SYSTEM' AND actor_id IS NULL AND action = 'LISTING_AUTO_HIDDEN' AND target_type = 'LISTING'
     AND num_nonnulls(triggering_report_id, qualifying_count, report_threshold, policy_version) = 4
     AND qualifying_count >= report_threshold AND report_threshold > 0 AND policy_version > 0)
);

-- Keep decision membership after clearance. Historical reports start unassigned.
ALTER TABLE listing_reports ADD COLUMN auto_hide_event_id UUID REFERENCES audit_log (id);
