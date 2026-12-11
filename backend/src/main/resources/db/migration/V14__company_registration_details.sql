CREATE TABLE company_registration_details (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    organization_id UUID UNIQUE REFERENCES organizations(id),
    name VARCHAR(255) NOT NULL,
    description VARCHAR(1000) NOT NULL
);
