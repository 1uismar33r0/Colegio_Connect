-- Older listings retain their original content; drafts can be completed before submission.
ALTER TABLE listings ADD COLUMN category_detail text;
ALTER TABLE listings ADD COLUMN draft_version bigint NOT NULL DEFAULT 0;
