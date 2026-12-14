CREATE TABLE interest_requests (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    listing_id UUID NOT NULL REFERENCES listings(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    submitted_by UUID NOT NULL REFERENCES users(id),
    support VARCHAR(1500) NOT NULL CHECK (length(trim(support)) > 0),
    submitted_at TIMESTAMPTZ NOT NULL,
    -- #52 must introduce decision metadata and consent rules before enabling transitions.
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status = 'PENDING'),
    UNIQUE (organization_id, listing_id)
);
CREATE INDEX idx_interest_company_time ON interest_requests(organization_id, submitted_at DESC, id DESC);
CREATE INDEX idx_interest_listing ON interest_requests(listing_id);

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
    'PROJECT_CLOSED', 'INTEREST_SENT'
));
