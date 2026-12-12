\set ON_ERROR_STOP on
BEGIN;
DO $guard$
BEGIN
    IF current_database() <> 'colegio_discovery_fixture'
       OR current_setting('colegio.fixture', true) IS DISTINCT FROM 'disposable-local'
       OR EXISTS (SELECT FROM users) OR EXISTS (SELECT FROM organizations)
       OR EXISTS (SELECT FROM listings) THEN
        RAISE EXCEPTION 'Expected an empty, explicitly marked disposable workload database';
    END IF;
END $guard$;

CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE FUNCTION pg_temp.fixture_id(kind text, n integer) RETURNS uuid
LANGUAGE sql IMMUTABLE AS $$ SELECT md5(kind || ':' || n)::uuid $$;

-- Only the disposable login credential varies between runs.
CREATE TEMP TABLE fixture_password AS
    SELECT '{bcrypt}' || crypt(:'password', gen_salt('bf', 10)) AS hash;
INSERT INTO users(id, email, password_hash, account_type, email_verified)
SELECT pg_temp.fixture_id('user', n), 'fixture' || n || '@example.invalid', hash,
       CASE WHEN n <= 25 THEN 'EXTERNAL_ORGANIZATION' ELSE 'UPRM_MEMBER' END, true
FROM generate_series(1,1000) n CROSS JOIN fixture_password;

INSERT INTO organizations(id,name,org_type,approval_status)
SELECT pg_temp.fixture_id('org', n), 'Synthetic partner ' || n,
       CASE WHEN n <= 25 THEN 'EXTERNAL_COMPANY' WHEN n <= 40 THEN 'UPRM_OFFICE'
            ELSE 'UPRM_DEPARTMENT' END, 'APPROVED'
FROM generate_series(1,50) n;

INSERT INTO role_assignments(id,user_id,role,organization_id)
SELECT pg_temp.fixture_id('role', n), pg_temp.fixture_id('user', n),
       CASE WHEN n <= 25 THEN 'COMPANY' WHEN n <= 50 THEN 'INSTITUTIONAL' ELSE 'STUDENT' END,
       CASE WHEN n <= 50 THEN pg_temp.fixture_id('org', n) END
FROM generate_series(1,1000) n;

INSERT INTO capstone_teams(id,name,owner_user_id)
SELECT pg_temp.fixture_id('team', n), 'Synthetic capstone team ' || n,
       pg_temp.fixture_id('user', 50+n) FROM generate_series(1,25) n;

WITH distribution AS (
    SELECT n, 1 + ((n * 17 + n / 50) % 50) AS org, 1 + (n / 10 % 25) AS team,
           n % 10 = 0 AS project, (n * 37 % 101) AS state_bucket,
           (ARRAY['Coastal','Robotics','Energy','Materials','Ecology','Software','Design'])[1+n%7] AS topic
    FROM generate_series(1,5000) n
), fixture AS (
    SELECT *, CASE WHEN state_bucket < 66 THEN 'PUBLISHED' WHEN state_bucket < 77 THEN 'DRAFT'
        WHEN state_bucket < 85 THEN 'CLOSED' WHEN state_bucket < 92 THEN 'IN_REVIEW'
        WHEN state_bucket < 96 THEN 'HIDDEN' WHEN state_bucket < 99 THEN 'REJECTED' ELSE 'REMOVED' END AS state,
        CASE WHEN project THEN 'CAPSTONE'
             WHEN org <= 25 THEN (ARRAY['INTERNSHIP','JOB','COOP','CAPSTONE'])[1+(n/7)%4]
             ELSE (ARRAY['JOB','INTERNSHIP','COOP','RESEARCH_POSITION','RESEARCH_PARTICIPATION','CAPSTONE'])[1+(n/7)%6]
        END AS category,
        :'anchor'::date::timestamptz AS anchor
    FROM distribution
)
INSERT INTO listings(id,publisher_user_id,organization_id,capstone_team_id,title,summary,tags,
                     opportunity_type,category_detail,trust_label,status,created_at,posted_at,closes_at)
SELECT pg_temp.fixture_id('listing',n), pg_temp.fixture_id('user',CASE WHEN project THEN 50+team ELSE org END),
       CASE WHEN NOT project THEN pg_temp.fixture_id('org',org) END,
       CASE WHEN project THEN pg_temp.fixture_id('team',team) END,
       topic || ' ' || lower(category) || ' ' || n, 'Synthetic ' || topic || ' opportunity for an interdisciplinary team.',
       ARRAY[lower(topic)],category,topic || ' project work',
       CASE WHEN project THEN 'VERIFIED_STUDENT_PROJECT' WHEN org <= 25 THEN 'APPROVED_EXTERNAL_COMPANY'
            ELSE 'VERIFIED_UPRM_INSTITUTION' END,
       state, anchor - (60+n%40)*interval '1 day',
       CASE WHEN state IN ('PUBLISHED','CLOSED','HIDDEN','REMOVED') THEN anchor - (1+n%30)*interval '1 day' END,
       CASE WHEN state='CLOSED' OR (state='PUBLISHED' AND n%19=0) THEN anchor - interval '1 hour'
            ELSE anchor + (2+n%90)*interval '1 day' END
FROM fixture;
ANALYZE;
COMMIT;
