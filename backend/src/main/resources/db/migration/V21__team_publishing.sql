-- V6 owner_user_id is the permanent owner. Additional members join by consent.
CREATE TABLE capstone_team_members (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    team_id UUID NOT NULL REFERENCES capstone_teams(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    alias VARCHAR(60) CHECK (length(trim(alias)) > 0),
    UNIQUE (team_id, user_id)
);
CREATE INDEX idx_team_members_user ON capstone_team_members(user_id);
CREATE INDEX idx_teams_owner ON capstone_teams(owner_user_id);
-- Projects are V6 listings. V15 category_detail holds the support request.
ALTER TABLE audit_log DROP CONSTRAINT ck_audit_log_target_type;
ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_target_type CHECK (
    target_type IN ('USER','ORGANIZATION','LISTING','SPONSORSHIP_REQUEST','TEAM')
);
ALTER TABLE audit_log DROP CONSTRAINT ck_audit_log_action;
ALTER TABLE audit_log ADD CONSTRAINT ck_audit_log_action CHECK (action IN (
    'ROLE_ASSIGNED', 'ROLE_REVOKED', 'ORGANIZATION_APPROVED', 'ORGANIZATION_REJECTED',
    'LISTING_APPROVED', 'LISTING_REJECTED', 'LISTING_CLEARED', 'LISTING_HIDDEN',
    'LISTING_REMOVED', 'POSTER_FLAG_CLEARED', 'ACCOUNT_SUSPENDED', 'SPONSORSHIP_ACCEPTED',
    'LISTING_AUTO_HIDDEN',
    'TEAM_CREATED',
    'TEAM_INVITE_REQUESTED',
    'TEAM_INVITE_WITHDRAWN',
    'TEAM_JOINED',
    'TEAM_LEFT',
    'TEAM_MEMBER_REMOVED',
    'PROJECT_CREATED',
    'PROJECT_EDITED',
    'PROJECT_SUBMITTED',
    'PROJECT_REOPENED',
    'PROJECT_CLOSED'
));
