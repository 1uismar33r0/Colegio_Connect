-- US1: a verified UPRM member gets the global Student role. RegistrationService now assigns it when
-- the email is verified. This gives it to UPRM members who verified before that change.
INSERT INTO role_assignments (user_id, role)
SELECT id, 'STUDENT' FROM users
 WHERE account_type = 'UPRM_MEMBER' AND email_verified
ON CONFLICT DO NOTHING;
