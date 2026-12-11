-- #18: a research-participation listing can link to an external form (Google Forms, Qualtrics).
-- Optional. Only research participation, and only https links.
ALTER TABLE listings ADD COLUMN external_form_url VARCHAR(500);
ALTER TABLE listings ADD CONSTRAINT ck_listing_external_form_url CHECK (
    external_form_url IS NULL
    OR (opportunity_type = 'RESEARCH_PARTICIPATION' AND external_form_url LIKE 'https://%')
);
