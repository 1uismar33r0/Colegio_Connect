-- A poster-level moderation restriction, independent of login/suspension and organization approval.
ALTER TABLE users ADD COLUMN listing_review_required BOOLEAN NOT NULL DEFAULT FALSE;

-- V6 REMOVED is the terminal confirmed-violation state, including rows that predate this flag.
UPDATE users poster SET listing_review_required = TRUE
 WHERE EXISTS (SELECT 1 FROM listings listing
                WHERE listing.publisher_user_id = poster.id AND listing.status = 'REMOVED');
