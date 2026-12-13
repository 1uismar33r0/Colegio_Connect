# Ordinary applications and contact consent

**Scope update, December 11, 2026 (#31/#33).** Applications now work on every discoverable organization listing, from companies and from UPRM offices and departments, in every category they publish. This includes company capstone calls (I10). Office publishers see their own applicants and can request contact through `/api/institution/listings/{id}/applicants`, with the same original-poster, field-snapshot and consent rules as companies. Student team projects still take no applications (#50). See [TE-29](../testing/test-evidence.md#te-29). The text below describes the original company-internship slice; its rules now apply to both kinds of publisher.

This local prototype implements the company-internship slice of #31/#69 and #33/#70. The approved proposal gives students control over which fields accompany a response and restricts publishers to respondents to their own listings. The requested ordinary-application introduction is an extension for team review. Sponsorship requests from companies to student teams, and team-member decisions under #50/#52, remain separate.

## Publisher navigation

Open **Responses** in the office area or **Student responses** in the company area. Choose one of your submitted opportunities to load its applicants. The page checks the current organization and keeps drafts out of the list. A link to another poster's listing does not open an application. The server rechecks ownership and current access for each request.

## Information and consent

The student owns a private application profile containing two optional, structured fields, study area and study level. These prototype choices avoid soliciting identifying free text. The student can select either, both, or neither per internship. The preview names the organization and shows the selected values. The server checks the values against the current profile and persists only those values in the existing V7 response snapshot, together with the submission time and consent version. Later profile edits do not change the snapshot. One student/listing pair has one receipt, including after retries. Withdrawal ends company access and does not create a new consent if the student clicks Apply again.

| Stage | Company representative | Student |
|---|---|---|
| Applied | Listing, opaque application receipt, time, status and selected profile values | Own receipt and the same snapshot |
| Contact requested | Sees which applicant will receive the representative's own verified email on acceptance | Sees the organization, listing, own verified address to be shared, and that the original representative will share a verified business address |
| Accepted | Sees the agreed student and representative emails for this application | Sees the same pair of addresses |
| Declined | Sees the decision without either contact field | Sees the decision without either contact field |
| Withdrawn | Application removed from applicant lists and detail access denied | Withdrawn receipt; no contact fields returned |

An offer records the requesting publisher, offered address, and time. A student's decision belongs to that response and records the outcome and time. Acceptance binds the authenticated student's confirmed address. Decline stores no student contact address in the introduction. A decided offer cannot be converted into acceptance later. Addresses already read by a recipient cannot be recalled. Notifications are delivered through the existing after-commit SMTP infrastructure to one recipient each; the body asks the recipient to sign in. Email contains no applicant fields, counterpart address, title, decision or contact link.

## Access and limits

The server rechecks verified student eligibility, current discoverability and closing time for new submissions. Company reads and requests require the original poster, a verified active external account, a current scoped COMPANY role and approved organization. A colleague's role in the same organization is insufficient. Company dashboard counts and active rows use the same original-poster scope. Contact projection also requires active response, acceptance, original requester and current eligibility of both parties. The introduction exposes no student directory or user lookup. Historical snapshots without this version of consent are excluded from the new publisher view.

Additional profile fields, retention after withdrawal, and ordinary introductions as a product policy remain for the team. The human authorization/contact-release pair review is unassigned. No teammate participation, security sign-off, hosted CI result or sponsorship acceptance is claimed. Keep this work local pending the required review. See [TE-24](../testing/test-evidence.md#te-24) for verification and the local walkthrough.

The company and institutional applicant URL families each require a listing of the corresponding source. List, detail and contact requests through the other family return 404, including for the original poster. Ownership, current membership and contact consent checks still apply.
