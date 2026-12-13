-- No accounts or credentials are created by inviting someone.
CREATE TABLE invitation_cooldowns (
    recipient_digest bytea PRIMARY KEY,
    expires_at timestamptz NOT NULL
);
