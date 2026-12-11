-- Issue #10: serialize administrator role changes and make initial bootstrap one-time.
CREATE TABLE role_admin_state (
    id                     SMALLINT PRIMARY KEY CHECK (id = 1),
    bootstrap_completed_at TIMESTAMPTZ,
    bootstrap_user_id      UUID
);

-- Preserve initialized installations, including legacy self-attributed bootstrap grants
-- that were later revoked. A fresh installation may still bootstrap its first moderator.
INSERT INTO role_admin_state (id, bootstrap_completed_at)
SELECT 1, CASE WHEN EXISTS (SELECT 1 FROM role_assignments WHERE role = 'MODERATOR' AND organization_id IS NULL)
    OR EXISTS (SELECT 1 FROM audit_log WHERE action = 'ROLE_ASSIGNED' AND target_type = 'USER' AND actor_id = target_id)
    THEN CURRENT_TIMESTAMP END;

-- Exact case-normalized administrator lookup without scanning every account.
CREATE INDEX idx_users_normalized_email ON users ((lower(email)));

ALTER TABLE audit_log DROP CONSTRAINT ck_audit_log_attribution;
ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_attribution CHECK (
    (actor_kind = 'USER' AND actor_id IS NOT NULL AND action <> 'LISTING_AUTO_HIDDEN'
     AND num_nonnulls(triggering_report_id, qualifying_count, report_threshold, policy_version) = 0)
    OR
    (actor_kind = 'SYSTEM' AND actor_id IS NULL AND action = 'LISTING_AUTO_HIDDEN' AND target_type = 'LISTING'
     AND num_nonnulls(triggering_report_id, qualifying_count, report_threshold, policy_version) = 4
     AND qualifying_count >= report_threshold AND report_threshold > 0 AND policy_version > 0)
    OR
    (actor_kind = 'SYSTEM' AND actor_id IS NULL AND action = 'ROLE_ASSIGNED' AND target_type = 'USER'
     AND num_nonnulls(triggering_report_id, qualifying_count, report_threshold, policy_version) = 0)
);
