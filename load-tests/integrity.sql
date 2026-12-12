WITH records AS (
    SELECT l.*, u.email_verified AND u.status='ACTIVE' AND CASE l.trust_label
        WHEN 'VERIFIED_STUDENT_PROJECT' THEN t.owner_user_id=u.id AND u.account_type='UPRM_MEMBER' AND r.role='STUDENT'
        WHEN 'APPROVED_EXTERNAL_COMPANY' THEN o.org_type='EXTERNAL_COMPANY' AND o.approval_status='APPROVED'
            AND u.account_type='EXTERNAL_ORGANIZATION' AND r.role='COMPANY'
        WHEN 'VERIFIED_UPRM_INSTITUTION' THEN o.org_type IN ('UPRM_OFFICE','UPRM_DEPARTMENT')
            AND u.account_type='UPRM_MEMBER' AND r.role='INSTITUTIONAL' END AS eligible
    FROM listings l JOIN users u ON l.publisher_user_id=u.id
    LEFT JOIN organizations o ON o.id=l.organization_id
    LEFT JOIN capstone_teams t ON t.id=l.capstone_team_id
    LEFT JOIN role_assignments r ON r.user_id=u.id AND r.organization_id IS NOT DISTINCT FROM l.organization_id
)
SELECT json_build_object(
    'users',(SELECT count(*) FROM users), 'organizations',(SELECT count(*) FROM organizations),
    'teams',(SELECT count(*) FROM capstone_teams), 'listings',count(*),
    'ineligiblePublishers',count(*) FILTER (WHERE eligible IS NOT TRUE),
    'discoverable',count(*) FILTER (WHERE eligible AND status='PUBLISHED' AND closes_at>:'anchor'::date::timestamptz),
    'categories',(SELECT json_object_agg(opportunity_type,n) FROM (SELECT opportunity_type,count(*) n FROM records GROUP BY 1) d),
    'states',(SELECT json_object_agg(status,n) FROM (SELECT status,count(*) n FROM records GROUP BY 1) d),
    'sources',(SELECT json_object_agg(trust_label,n) FROM (SELECT trust_label,count(*) n FROM records GROUP BY 1) d),
    'listingDigest',md5(string_agg(md5(row_to_json(records)::text),'' ORDER BY id))
) FROM records;
