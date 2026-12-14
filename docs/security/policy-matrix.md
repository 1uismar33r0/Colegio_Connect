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

First verification gives every UPRM member baseline global `STUDENT` permissions (US1), including office staff who may apply as students. V19 backfills previously verified members. Moderators grant `INSTITUTIONAL` and `MODERATOR` separately. Company access requires organization approval.

Under #129, moderators can revoke and restore `STUDENT` with an audit record. Login and repeat verification preserve that decision. The directory and account details include verification status, never credentials. Invitations grant nothing. Recipients register and verify through the usual flow.

The December 11 decision for #129 makes STUDENT an initial grant. An active verified moderator may subsequently revoke or restore the global role with audit. Login and repeat verification must preserve that decision. At #152 head `9ceb49e`, the role service still rejects both moderator operations. The #129 implementation and security review are pending.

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
| Role management | `canModerate` + role service | A moderator can manage global STUDENT and MODERATOR roles and INSTITUTIONAL roles for approved UPRM offices or departments. The role service rechecks authority under lock, prevents self-removal of MODERATOR and rejects COMPANY changes. Company approval remains separate. |

## Where each endpoint is checked

Every `/api` route except the public ones below goes through `SecurityConfig`, which requires a session and `isActive`. Writes also require CSRF.

**Public:** `POST /api/auth/register`, `/verify`, `/resend`, `/login`, `GET /api/auth/csrf`, health checks, API docs and the frontend pages.

**Logout:** `POST /api/auth/logout` is handled by the Spring Security logout filter in `SecurityConfig`, not by a controller. It needs the CSRF token, ends the session and returns 204.

| Endpoint | Check |
| --- | --- |
| `GET /api/auth/me` | Signed in + `isActive` |
| `GET /api/listings/feed`, `GET /api/listings/{id}/details` | Signed in + `isActive`. The query returns only published, unexpired listings from eligible publishers. |
| `POST /api/listings/{id}/reports` | Signed in + `isActive`. Service requires an active, verified account (see exceptions). |
| `GET /api/me/activity` | `@authz.canStudent` |
| `GET`, `POST /api/admin/organizations/offices` | `@authz.canModerate` on the controller. `POST` rechecks the moderator role inside the creation lock and audits `ORGANIZATION_CREATED`. Only `UPRM_OFFICE` and `UPRM_DEPARTMENT` can be created; a new record grants no access until a moderator assigns the institutional role ([TE-36](../testing/test-evidence.md#te-36)). |
| `GET /api/me/saved-listings`, `GET`, `PUT`, `DELETE /api/me/saved-listings/{listingId}` | `@authz.canStudent` on the controller (#23). Every query is scoped to the caller's user ID, so a student never sees or changes another student's saves. `PUT` saves only a listing that is discoverable now (the feed's eligibility rule, in the same statement as the insert); anything else returns the same 404 as an unknown ID. `DELETE` works in any listing state. The list returns no content for a saved listing that left discovery. |
| `GET /api/institution/overview` | `DashboardAccess.requireOffice` |
| `GET /api/company/dashboard` | `DashboardAccess.companyForDashboard` |
| `GET`, `POST /api/company/listings`, `PUT /api/company/listings/{id}`, `POST /api/company/listings/{id}/{action}` | `DashboardAccess.companyForDashboard` + listing owner + `ListingLifecycleService` |
| `GET`, `POST /api/institution/listings`, `PUT /api/institution/listings/{id}`, `POST /api/institution/listings/{id}/{action}` | `DashboardAccess.requireOffice` for reads. Writes check and lock the active, verified UPRM account, its institutional grant and the matching office or department. Existing drafts require the original publisher. Transitions use `ListingLifecycleService`. |
| `GET`, `PUT /api/student/application-profile`, `GET /api/student/applications` | Student check in `ApplicationService` (see exceptions). Only the caller's own profile and applications. |
| `POST /api/listings/{id}/applications` | Student check + application rules below |
| `POST /api/student/applications/{id}/withdraw`, `POST /api/student/applications/{id}/decision` | Student check + the caller must own the application |
| `GET /api/company/listings/{id}/applicants`, `GET /api/company/listings/{id}/applicants/{applicantId}`, `POST .../request-contact` | Original publisher of the listing, still a `COMPANY` member of an approved company (`CompanyPublishing.lock`) |
| `GET /api/institution/listings/{id}/applicants`, `GET /api/institution/listings/{id}/applicants/{applicantId}`, `POST .../request-contact` | Original publisher of the listing, still an `INSTITUTIONAL` member of the office or department (`OfficePublishing.lock`) |
| All `/api/admin/**` (audit events, review queue, listing moderation, account restrictions, pending companies, company decisions, role assignments, user lookup) | `@PreAuthorize("@authz.canModerate(authentication)")` |

### Applications and contact release

Students can apply to any discoverable **organization** listing: company listings and office/department listings, in every category they publish (#31/#33). This includes company capstone calls (I10). Student team projects don't take applications; companies reach them through Express Interest (#50). `ApplicationService.lockPublisher` picks the check from the listing's source label: `CompanyPublishing.lock` for company listings and `OfficePublishing.lock` for office listings. The company and institution endpoint families call the same service, so access always depends on the listing's source and on the caller being its original poster.

| Action | Who | Checks |
| --- | --- | --- |
| Apply | Current student | The listing is a discoverable company or office listing. The publisher can't apply to their own listing. One application per student per listing (a retry returns the same one). The shared fields must match the student's current profile, so the student shares only what they saw in the preview. |
| See own applications, withdraw | The student who owns the application | Student check. Withdraw works only on an `ACTIVE` application. |
| See applicants | Original publisher only | Must still be a `COMPANY` member of the approved company, or an `INSTITUTIONAL` member of the office or department. Colleagues in the same organization, other organizations and moderators can't see applicants (they get 404). Only `ACTIVE` applications, and only the allowlisted fields (study area and level). |
| Request contact | Original publisher only | The application is `ACTIVE` and the student is still eligible. The publisher confirms the email shown in the preview. One request per application. |
| Accept or decline | The student who owns the application | Only a pending request from the current publisher, who must still be eligible. To accept, the student confirms their own email. |
| Contact release | — | Both emails are returned only when the request is `ACCEPTED`, the application is `ACTIVE`, the publisher still holds their role (`COMPANY` in an approved company, or `INSTITUTIONAL` in the office or department), and both the publisher and the student still have active, verified accounts. If any of this changes later, the emails stop showing. |

### Row-lock order

Writes that depend on another account take row locks in this order:

1. **Listing row** (`FOR UPDATE`). Apply, request contact, accept/decline and report intake lock the listing first, so all of these writes for the same listing happen one at a time.
2. **Account and role rows** (`FOR SHARE`). If a suspension or role revocation commits first, the eligibility check sees it and the action is denied. If the action gets its shared lock first, the suspension or revocation waits until the action finishes.
3. **Application row** (`FOR UPDATE`), when the action changes an application.

Request contact locks the application row before it rechecks the student, but it already holds the listing lock, so other operations that lock the same listing must wait. Withdraw changes only the student's own application, so it skips the listing lock and goes straight to steps 2 and 3. It coordinates with contact requests through the application row: both take `FOR UPDATE` on the same application, so a withdrawal and a contact request for that application run one after the other. New writes in this area should follow the same order.

### Accepted exceptions

Two services repeat a shared check inside their own SQL instead of calling `AuthorizationPolicy`:

- `ApplicationService` checks the student with the same rules as `canActAsStudent`.
- `ListingReportService` checks for an active, verified account.

They do this on purpose. The eligibility check and the protected write share a transaction. Step 2 above describes how a concurrent suspension or revocation is ordered. A plain `@authz` call can't hold that lock. The rules are the same as the shared checks. If a shared rule changes, these two queries must change too.

## Matrix

Every action requires `isActive`.

| Action | Allowed role | Extra checks | Status on main |
| --- | --- | --- | --- |
| Browse, search and open listings | Any signed-in role | — | Done |
| Save listings | `STUDENT` | — | Not built (#23) |
| Respond to a listing | `STUDENT` | Student picks which fields to share | Done for company and office listings in every category; not for student team projects (#31) |
| Report a listing | Any active, verified account (US10: "As a user") | One report per account per listing | Done (#37) |
| Publish institutional listings | `INSTITUTIONAL` | Membership in the office or department; original publisher for edits | Drafts and submission done for all six categories (#18, #20) |
| Publish jobs, internships, COOP, capstone calls | `COMPANY` | Membership + organization approved | Drafts and submission done for these four categories (#18, #20). |
| View respondents | `INSTITUTIONAL`, `COMPANY` | Original publisher of the listing | Done for company and office listings (#33) |
| Request contact, accept or decline | Original publisher / `STUDENT` owner | See applications and contact release | Done for company and office listings |
| Publish a student capstone project | `STUDENT` | Team membership | Not built (#48) |
| Send Express Interest | `COMPANY` | Membership + organization approved | Not built (#50) |
| Accept or decline Express Interest | `STUDENT` | Team membership | Not built (#52) |
| Approve companies and assign roles | `MODERATOR` | — | Done (#10, #16) |
| Listing decisions | `MODERATOR` | Case revision must match | Done: approve, reject, hide, clear, remove (#39) |
| Account restrictions | `MODERATOR` | — | Done: suspend, and clear the poster review flag. No unsuspend or other restriction yet (#39) |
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

### Company tab and moderator oversight

The Company tab uses the current account roles to choose a view. An active moderator can inspect external organization names, approval states and submitted listing titles and states. The two paged GET routes under `/api/admin/companies` recheck moderator authority on the server. Drafts and applicant data are excluded from the oversight queries. Company and listing decisions use the existing moderation endpoints. A dual-role user can select the representative context, where the existing organization and original-publisher checks still govern posting, applications and contact access.
