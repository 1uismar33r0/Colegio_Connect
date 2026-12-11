# Authorization policy matrix

Issue #9. Source: approved proposal, Table 2, Figure 3 and Access model (p. 14). Checked against main `7f5a79e` on December 11, 2026.

## Role names

The database uses the names agreed in V1. They map to the proposal like this:

| Code (V1) | Proposal role |
| --- | --- |
| `STUDENT` | Student |
| `INSTITUTIONAL` | UPRM Faculty / Office / Department |
| `COMPANY` | External Company |
| `MODERATOR` | Admin / Moderator |

Issue #9 lists the names `FACULTY_OFFICE_DEPT`, `EXTERNAL_COMPANY` and `ADMIN_MODERATOR`. The team kept the V1 names above instead, and this table is the mapping.

A user can hold more than one role. Roles are loaded as `ROLE_*` authorities at login and returned as `roles` by `POST /api/auth/login` and `GET /api/auth/me`, for the UI only. The server never trusts the session roles for a decision. It always rechecks the current role in the database.

Login 403 responses include a stable `code` so the frontend does not depend on the message text:

| `code` | Meaning |
| --- | --- |
| `EMAIL_NOT_VERIFIED` | Correct password, but the email is not verified yet |
| `ACCOUNT_SUSPENDED` | Correct password, but the account is suspended |

## Shared checks

| Check | Where | Purpose |
| --- | --- | --- |
| Account status | `AuthorizationPolicy.isActive` | Account exists and is not suspended. `SecurityConfig` applies it to every authenticated request, so a user suspended after login is blocked on the next request. |
| Organization membership | `AuthorizationPolicy.hasRoleIn` | User has the role inside that organization. |
| Approval status | `AuthorizationPolicy.isApproved` | An administrator approved the organization. |
| Moderator | `AuthorizationPolicy.canModerate` / `canModerateUser` | Active, verified UPRM account with a current global `MODERATOR` role. Checked from the database on every request, so a revoked moderator is denied right away, even with an open session. |
| Student | `AuthorizationPolicy.canStudent` / `canActAsStudent` | Active, verified UPRM account with a current global `STUDENT` role. |
| Office member | `DashboardAccess.requireOffice` | Active, verified UPRM account with the `INSTITUTIONAL` role in that office or department. |
| Approved company member | `DashboardAccess.requireApprovedCompany` / `companyForDashboard` | Active, verified external account with the `COMPANY` role in an approved company. |
| Listing ownership | `ListingLifecycleService`, `CompanyPublishing.lock` | Only the recorded publisher can change a listing, and only while they still have the right role in its organization or team. Company approval and the allowed categories also apply. See the [transition and actor matrix](../listings/lifecycle.md). |
| Role management | `canModerate` + role service | A moderator can grant and revoke institutional, moderator or approved company roles. The service rechecks the caller after taking the role lock. Self-revocation is blocked. See the [role reconciliation](../roles/reconciliation-123-124-125.md). |

## Where each endpoint is checked

Every `/api` route except the public ones below goes through `SecurityConfig`, which requires a session and `isActive`. Writes also require CSRF.

**Public:** `POST /api/auth/register`, `/verify`, `/resend`, `/login`, `GET /api/auth/csrf`, health checks, API docs and the frontend pages.

| Endpoint | Check |
| --- | --- |
| `GET /api/auth/me` | Signed in + `isActive` |
| `GET /api/listings/feed`, `GET /api/listings/{id}/details` | Signed in + `isActive`. The query returns only published, unexpired listings from eligible publishers. |
| `POST /api/listings/{id}/reports` | Signed in + `isActive`. Service requires an active, verified account (see exceptions). |
| `GET /api/me/activity` | `@authz.canStudent` |
| `GET /api/institution/overview` | `DashboardAccess.requireOffice` |
| `GET /api/company/dashboard` | `DashboardAccess.companyForDashboard` |
| `GET`, `POST /api/company/listings`, `PUT /api/company/listings/{id}`, `POST /api/company/listings/{id}/{action}` | `DashboardAccess.companyForDashboard` + listing owner + `ListingLifecycleService` |
| `GET`, `PUT /api/student/application-profile`, `POST /api/listings/{id}/applications`, `GET /api/student/applications`, `POST /api/student/applications/{id}/withdraw`, `POST /api/student/applications/{id}/decision` | Student check in `ApplicationService` (see exceptions) |
| `GET /api/company/listings/{id}/applicants`, `GET /api/company/listings/{id}/applicants/{applicantId}`, `POST .../request-contact` | Listing owner + approved company member (`CompanyPublishing.lock`) |
| All `/api/admin/**` (audit events, review queue, listing moderation, account restrictions, pending companies, company decisions, role assignments, user lookup) | `@PreAuthorize("@authz.canModerate(authentication)")` |

### Accepted exceptions

Two services repeat a shared check inside their own SQL instead of calling `AuthorizationPolicy`:

- `ApplicationService` checks the student with the same rules as `canActAsStudent`.
- `ListingReportService` checks for an active, verified account.

They do this on purpose. The SQL uses `FOR SHARE` row locks in the same transaction, so a role revocation or suspension that happens at the same time is seen before the write. A plain `@authz` call can't hold that lock. The rules are the same as the shared checks. If a shared rule changes, these two queries must change too.

## Matrix

Every action requires `isActive`.

| Action | Allowed role | Extra checks | Status on main |
| --- | --- | --- | --- |
| Browse, search and open listings | Any signed-in role | — | Done |
| Save listings | `STUDENT` | — | Not built (#23) |
| Respond to a listing | `STUDENT` | Student picks which fields to share | Done for company listings (#31) |
| Report a listing | Any active, verified account (US10: "As a user") | One report per account per listing | Done (#37) |
| Publish institutional listings | `INSTITUTIONAL` | Membership in the organization | Not built (#18, #20) |
| Publish jobs, internships, COOP, capstone calls | `COMPANY` | Membership + organization approved | Done (#18, #20) |
| View respondents | `INSTITUTIONAL`, `COMPANY` | Owner of the listing | Done for companies; offices not built (#33) |
| Publish a student capstone project | `STUDENT` | Team membership | Not built (#48) |
| Send Express Interest | `COMPANY` | Membership + organization approved | Not built (#50) |
| Accept or decline Express Interest | `STUDENT` | Team membership | Not built (#52) |
| Approve companies and assign roles | `MODERATOR` | — | Done (#10, #16) |
| Review reports, hide or remove listings, restrict accounts | `MODERATOR` | — | Done (#39) |
| Review audit history | `MODERATOR` | — | Done (#15) |

When a "Not built" action is added, its endpoint must use the shared checks above (or document a new exception here) and add a case to the negative-authorization harness (#12).

## Privacy rule

Companies cannot search or browse students. A company sees a student's data only when
that student responds to its listing, or a student team accepts its Express Interest.

## Dashboard reads

| Read | Current persisted entitlement | Returned scope |
| --- | --- | --- |
| Discovery feed | Active authenticated account; publisher eligibility is checked in the query | Published, unexpired organization/team records only; current publisher role, account and owner approval checked; public organization/team name and trust label, no publisher contact |
| Student activity | Verified UPRM account with current global `STUDENT` assignment | Only the session user's response and saved counts |
| Office overview | Verified UPRM account with current `INSTITUTIONAL` assignment in the selected office/department | That organization only; omission allowed only for one eligible membership |
| Company dashboard | Verified external account with current `COMPANY` assignment in an approved company | That company only; a separate pending applicant ownership link allows a read-only pending status, with no listings or responses |
| Listing decisions and account restrictions | Active verified UPRM moderator with a global assignment. Writes require CSRF. | The [moderation contract](../listings/moderation.md) defines outcomes, account restrictions and audit attribution. |
| Review queue | Verified UPRM account with current global `MODERATOR` assignment | Pending companies and distinct open reported listings; no reporter identity or report detail |
| Report intake | Active verified session, CSRF and current listing discovery eligibility on first submission | One report per account per listing. Valid retries preserve the original row. The [report policy](../listings/reporting.md#auto-hide-proposal) defines which reports count toward a SYSTEM hold and which reports a moderator clears. |

The pending applicant ownership link never grants `COMPANY` authority. Current status and assignments are checked on every dashboard request; an ambiguous company or office selection returns 409. Trust labels are set by the server from the publisher's role, owner and approval data, never from the request. See [dashboard contract](../roles/dashboard-api-contract.md) and [role reconciliation](../roles/reconciliation-123-124-125.md).

## Render staging public boundary (Issue #4)

The React shell and known browser deep links are anonymous GET resources; they grant no backend role. Business `/api` routes retain the current session/role/organization checks and CSRF protection. The status-only health/readiness routes are public. Mailpit's SMTP and inbox bind inside the container to loopback and are not routed by Spring. With remote mailbox retrieval unavailable, the staging profile disables registration and resend by default; local development remains enabled. No public verification-code inspection or email-verification bypass is approved. Cristian must review the security configuration and this gate before integration.
