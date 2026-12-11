# Authorization policy matrix

Issue #9. Source: approved proposal, Table 2, Figure 3 and Access model (p. 14).

## Role names

The database uses the names agreed in V1. They map to the proposal like this:

| Code (V1) | Proposal role |
| --- | --- |
| `STUDENT` | Student |
| `INSTITUTIONAL` | UPRM Faculty / Office / Department |
| `COMPANY` | External Company |
| `MODERATOR` | Admin / Moderator |

A user can hold more than one role. Roles are loaded as `ROLE_*` authorities at login and returned as `roles` by `POST /api/auth/login` and `GET /api/auth/me`, for the UI only. Server checks always use `@authz`.

Login 403 responses include a stable `code` so the frontend does not depend on the message text:

| `code` | Meaning |
| --- | --- |
| `EMAIL_NOT_VERIFIED` | Correct password, but the email is not verified yet |
| `ACCOUNT_SUSPENDED` | Correct password, but the account is suspended |

## Shared checks

Defined in `security/AuthorizationPolicy` and used from `@PreAuthorize` as `@authz.*`.

| Check | Method | Purpose |
| --- | --- | --- |
| Account status | `isActive(authentication)` | Account exists and is not suspended. Applied to every authenticated request in `SecurityConfig`, so a user suspended after login is blocked right away. |
| Organization membership | `hasRoleIn(authentication, role, orgId)` | User has the role inside that organization. |
| Approval status | `isApproved(orgId)` | An administrator approved the organization. |
| Moderator actions | `canModerate(authentication)` | In the dashboard branch, account must be active, email verified, and a UPRM member with a current global persisted `MODERATOR` assignment. Used for audit-history reading, pending-company queue access, role administration and company decisions, so revocation denies the next request even with an existing session. |
| Role management | `canModerate(authentication)` | A current verified UPRM moderator can grant and revoke institutional, moderator or approved scoped company roles through `/api/admin/role-assignments`. The service rechecks the caller after acquiring the role lock. Self-revocation is blocked. Bootstrap runs once and records an explicit SYSTEM grant. See the [role reconciliation](../roles/reconciliation-123-124-125.md). |
| Listing lifecycle ownership | `ListingLifecycleService` on the #19 branch | Recorded publisher plus current scope in its organization or team. Company approval and permitted category also apply. See the [transition and actor matrix](../listings/lifecycle.md). |

## Matrix

Every action requires `isActive`.

| Action | Allowed role | Extra checks | Milestone |
| --- | --- | --- | --- |
| Browse, search and open listings | Any signed-in role | — | M2 |
| Save listings | `STUDENT` | — | M2 |
| Respond to a listing | `STUDENT` | — | M3 |
| Report a listing | `STUDENT`, `INSTITUTIONAL`, `COMPANY` | — | M3 |
| Publish institutional listings | `INSTITUTIONAL` | Membership in the organization | M2 |
| Publish jobs, internships, COOP, capstone calls | `COMPANY` | Membership + organization approved | M2 |
| View respondents | `INSTITUTIONAL`, `COMPANY` | Ownership of the listing | M3 |
| Publish a student capstone project | `STUDENT` | Team membership | M4 |
| Accept or decline Express Interest | `STUDENT` | Team membership | M4 |
| Send Express Interest | `COMPANY` | Membership + organization approved | M4 |
| Approve companies and assign roles | `MODERATOR` | — | M1 (#10), M2 |
| Review reports, hide or remove listings, restrict accounts | `MODERATOR` | — | M3 |
| Review audit history | `MODERATOR` | — | M3 |

## Privacy rule

Companies cannot search or browse students. A company sees a student's data only when
that student responds to its listing, or a student team accepts its Express Interest.

## Issue #122 dashboard reads (main-based branch)

| Read | Current persisted entitlement | Returned scope |
| --- | --- | --- |
| Discovery feed | Active authenticated account; publisher eligibility is checked in the query | Published, unexpired organization/team records only; current publisher role, account and owner approval checked; public organization/team name and trust label, no publisher contact |
| Student activity | Verified UPRM account with current global `STUDENT` assignment | Only the session user's response and saved counts |
| Office overview | Verified UPRM account with current `INSTITUTIONAL` assignment in the selected office/department | That organization only; omission allowed only for one eligible membership |
| Company dashboard | Verified external account with current `COMPANY` assignment in an approved company | That company only; a separate pending applicant ownership link allows a read-only pending status, with no listings or responses |
| Listing decisions and account restrictions | Active verified UPRM moderator with a global assignment. Writes require CSRF. | The [moderation contract](../listings/moderation.md) defines outcomes, account restrictions and audit attribution. |
| Review queue | Verified UPRM account with current global `MODERATOR` assignment | Pending companies and distinct open reported listings; no reporter identity or report detail |
| Report intake | Active verified session, CSRF and current listing discovery eligibility on first submission | One report per account per listing. Valid retries preserve the original row. The [report policy](../listings/reporting.md#auto-hide-proposal) defines which reports count toward a SYSTEM hold and which reports a moderator clears. |

The pending applicant ownership link never grants `COMPANY` authority. Current status and assignments are checked on every dashboard request; an ambiguous company or office selection returns 409. External registration does not yet create applicant links. A future listing write service must derive trust labels from server-side role, owner and approval data; V6 CHECK/FK rules and the read query do not by themselves implement publishing review. See [dashboard contract](../roles/dashboard-api-contract.md) and [role reconciliation](../roles/reconciliation-123-124-125.md).

## Render staging public boundary (Issue #4)

The React shell and known browser deep links are anonymous GET resources; they grant no backend role. Business `/api` routes retain the current session/role/organization checks and CSRF protection. The status-only health/readiness routes are public. Mailpit's SMTP and inbox bind inside the container to loopback and are not routed by Spring. With remote mailbox retrieval unavailable, the staging profile disables registration and resend by default; local development remains enabled. No public verification-code inspection or email-verification bypass is approved. Cristian must review the security configuration and this gate before integration.

### Company tab and moderator oversight

The Company tab uses the current account roles to choose a view. An active moderator can inspect external organization names, approval states and submitted listing titles and states. The two paged GET routes under `/api/admin/companies` recheck moderator authority on the server. Drafts and applicant data are excluded from the oversight queries. Company and listing decisions use the existing moderation endpoints. A dual-role user can select the representative context, where the existing organization and original-publisher checks still govern posting, applications and contact access.