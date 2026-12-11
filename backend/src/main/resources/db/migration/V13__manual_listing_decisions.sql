ALTER TABLE listing_reports RENAME COLUMN auto_hide_event_id TO hold_event_id;
ALTER TABLE listing_reports DROP CONSTRAINT listing_reports_status_check;
ALTER TABLE listing_reports ADD CONSTRAINT listing_reports_status_check
    CHECK (status IN ('OPEN','CLEARED','RESOLVED'));

-- No further listing decision is possible after a confirmed removal.
UPDATE listing_reports r SET status = 'RESOLVED' FROM listings l
 WHERE l.id = r.listing_id AND l.status = 'REMOVED' AND r.status = 'OPEN';
