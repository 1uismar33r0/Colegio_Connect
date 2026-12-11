CREATE TABLE student_application_profiles (
    user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    study_area varchar(40),
    study_level varchar(40)
);

ALTER TABLE listing_responses ADD COLUMN consent_version integer;
CREATE TABLE application_introductions (
    response_id uuid PRIMARY KEY REFERENCES listing_responses(id) ON DELETE CASCADE,
    requested_by uuid NOT NULL REFERENCES users(id),
    requested_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    offered_email varchar(255) NOT NULL,
    decision varchar(10) CHECK (decision IN ('ACCEPTED','DECLINED')),
    decided_at timestamptz,
    accepted_email varchar(255),
    CHECK ((decision IS NULL) = (decided_at IS NULL)),
    CHECK ((accepted_email IS NOT NULL) = (decision IS NOT DISTINCT FROM 'ACCEPTED'))
);
