# Listing lifecycle · #19 (historical alias #61)

Figure 4 on page 17 of the [approved proposal](../project/sources/approved-proposal.pdf) begins with draft creation and ends at removal. Table 9 on page 14 governs the submission decision. The [baseline and plan](../superpowers/plans/2026-12-08-issue-19-lifecycle.md) records the live backlog and reviewed read foundations.

## Service contract

Call the Spring-managed `ListingLifecycleService` inside the backend. Supply the authenticated principal's UUID as `actorId` and the persisted listing UUID. Each command returns the committed destination on a standalone invocation and joins an enclosing caller transaction. #18 can create or edit a draft, validate category fields and call `submit` in one transaction. #20 and #39 need authenticated HTTP callers with CSRF protection before the publisher and moderator journeys can run from the UI. The only existing HTTP contract extended here is the audit event response.

| Starting state | Service call or trigger | Result | Authorization and audit effect |
| --- | --- | --- | --- |
| DRAFT | `submit(actorId, listingId)` | IN_REVIEW | Eligible owner. Default for all production submissions today, including new or flagged posters and student projects. |
| DRAFT | Same call, positive #17 decision | PUBLISHED | Eligible institutional or approved company owner, future deadline. Service-level coverage uses a test policy. |
| IN_REVIEW | `moderate(actorId, listingId, APPROVE)` | PUBLISHED | Current moderator and eligible publisher, future deadline. Records LISTING_APPROVED. |
| IN_REVIEW | `moderate(..., REJECT)` | REJECTED | Current moderator. Records LISTING_REJECTED. |
| REJECTED | `reopenDraft(actorId, listingId)` | DRAFT | Eligible owner. #18 can edit and call the normal submit path again. |
| PUBLISHED | `close(actorId, listingId)` or `closeExpired()` | CLOSED | Eligible owner, or server sweep at/past deadline. |
| CLOSED | `renew(actorId, listingId, newDeadline)` | PUBLISHED | Eligible owner, with a future replacement deadline. |
| PUBLISHED | `moderate(..., HIDE)` | HIDDEN | Current moderator. Records LISTING_HIDDEN. Automatic hiding on a qualifying report awaits #37. |
| HIDDEN, future deadline | `moderate(..., CLEAR)` | PUBLISHED | Current moderator and eligible publisher. Records LISTING_CLEARED. |
| HIDDEN, deadline reached or passed | `moderate(..., CLEAR)` | CLOSED | Current moderator. Applies the clearance and deadline edges atomically. Records one LISTING_CLEARED. |
| HIDDEN | `moderate(..., REMOVE)` | REMOVED | Current moderator confirms a violation. Records LISTING_REMOVED. |
| REMOVED | Any command | Terminal | All outgoing transitions conflict. |

Owner commands and expiry create no administrative audit events. Administrative events record the acting moderator, action, LISTING target, listing UUID and time through the existing mandatory-transaction audit service. A failed audit insert rolls back the listing update. V9 extends the existing action constraint and indexes published deadlines.

## Ownership, trust and time

**Decision for Gabriel before integration — who succeeds a departed poster?** Figure 2 and the [approved V6 model](../roles/dashboard-api-contract.md) distinguish the individual poster from the owning organization or team. The read contract gives eligible colleagues organization-level dashboard access. Figure 4 calls for an owner to close or renew. Neither source specifies delegation of writes or a transfer procedure. This branch keeps the original poster check. If that person loses their role or the team changes owners, neither the former poster nor an otherwise eligible colleague or successor can close, renew, reopen, or submit that listing. The feed excludes a listing whose poster loses eligibility. The deadline job and authorized moderators can still act within their own transitions. Gabriel should confirm whether to keep this rule, authorize specific owner representatives, or introduce explicit reassignment with attribution and trust revalidation.

**Expired clearance.** Figure 4 shows HIDDEN → PUBLISHED for clearance and PUBLISHED → CLOSED when the deadline passes. It leaves the timing of the two edges open. The service resolves them under one lock and persists CLOSED once. The feed never sees an intermediate publication. The moderator can resolve the case even if the poster departed. Both dates are preserved, and the moderator's LISTING_CLEARED event contains actor, listing target and time. Expiry adds no moderator action. If the audit write fails, the row stays HIDDEN. Confirm the immediate CLOSED result with the #39 caller before integration.

Figure 2 distinguishes the organization that owns a listing from its individual poster. With V6, the owner commands require the recorded publisher and current rights in that specific organization or team. An institutional publisher needs an active, verified UPRM account and the institutional role in the office or department. A company publisher needs an active, verified external account, the company role in the approved company, and a permitted category (job, internship, COOP or capstone). A student project needs the active, verified UPRM student with a current global student role who owns the recorded team. #48 can extend the team membership contract. Moderation requires the active, verified UPRM account with a persisted global MODERATOR role. Hiding, rejection and removal remain available to moderators when a publisher loses eligibility.

#17 can supply a single `ListingPublicationPolicy` bean with `canPublishDirectly(publisherId, listingId)`. It must decide from server-side flag, authorized source and clean publication history while submission holds the listing row lock. Table 9 allows an unflagged authorized institutional poster to publish directly. An approved company needs the required clean listing history. The proposal leaves the count unspecified. Student team submissions always go to review. A stored source label identifies the scope to validate and never grants direct publication. #37 still needs report intake, an approved threshold and audit attribution for automatic hiding. #39 needs to resolve report records alongside its listing action.

The UTC job runs once per minute by default. `app.listings.close-cron` accepts a Spring cron expression or `-` to disable scheduling. Discovery immediately excludes deadlines equal to or earlier than the shared clock, even between sweeps. PostgreSQL stores microseconds. On renewal the service truncates a supplied instant to that precision before comparing it with the clock. First publication fills `posted_at`; renewal and clearance preserve an existing publication time. Clearance preserves the deadline. A hidden row missing its deadline cannot be republished. Every interactive command locks its listing before applying the Figure 4 edge. The expiry update includes both the current status and the deadline in its predicate so a competing update is rechecked by PostgreSQL.

Owner commands scope the lookup to the authenticated poster and return 403 for a missing or inaccessible listing. Moderation checks entitlements before lookup and again after acquiring the lock. Only an authorized moderator gets 404 for a missing listing. A disallowed edge or unusable publication deadline returns 409. A missing moderation action on an authorized command is 400. See [test evidence](../testing/test-evidence.md#te-16) for the verified revision and open acceptance criteria.
