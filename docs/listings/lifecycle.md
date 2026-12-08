# Listing lifecycle and source review · #19/#61 and #17/#57

Figure 4 on page 17 of the [approved proposal](../project/sources/approved-proposal.pdf) begins with draft creation and ends at removal. Table 9 on page 14 governs the submission decision. The [baseline and plan](../superpowers/plans/2026-12-08-issue-19-lifecycle.md) records the live backlog and reviewed read foundations.

## Service contract

Call the Spring-managed `ListingLifecycleService` inside the backend. Supply the authenticated principal's UUID as `actorId` and the persisted listing UUID. Each command returns the committed destination on a standalone invocation and joins an enclosing caller transaction. #18 can create or edit a draft, validate category fields and call `submit` in one transaction. #20 and #39 need authenticated HTTP callers with CSRF protection before the publisher and moderator journeys can run from the UI.

| Starting state | Service call or trigger | Result | Authorization and audit effect |
| --- | --- | --- | --- |
| DRAFT | `submit(actorId, listingId)` | IN_REVIEW | Eligible owner requiring review under the [source policy](#source-policy). |
| DRAFT | Same call, direct publication permitted | PUBLISHED | Eligible unflagged institutional owner and future deadline. |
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

#37 still needs report intake, an approved threshold and audit attribution for automatic hiding. #39 needs to resolve report records alongside its listing action.

The UTC job runs once per minute by default. `app.listings.close-cron` accepts a Spring cron expression or `-` to disable scheduling. Discovery immediately excludes deadlines equal to or earlier than the shared clock, even between sweeps. PostgreSQL stores microseconds. On renewal the service truncates a supplied instant to that precision before comparing it with the clock. First publication fills `posted_at`; renewal and clearance preserve an existing publication time. Clearance preserves the deadline. A hidden row missing its deadline cannot be republished. Every interactive command locks its listing before applying the Figure 4 edge. The expiry update includes both the current status and the deadline in its predicate so a competing update is rechecked by PostgreSQL.

Owner commands scope the lookup to the authenticated poster and return 403 for a missing or inaccessible listing. Moderation checks entitlements before lookup and again after acquiring the lock. Only an authorized moderator gets 404 for a missing listing. A disallowed edge or unusable publication deadline returns 409. A missing moderation action on an authorized command is 400. See [test evidence](../testing/test-evidence.md#te-16) for the verified revision and open acceptance criteria.

## Source policy

Table 9 (p. 14) gives the source-specific rules. Figure 4 (p. 17) supplies the two draft submission edges. C9 (pp. 20, 26) ties limited moderation capacity to lifecycle tests. The existing discovery query excludes every in-review listing. A source badge identifies who posted an opportunity and remains the same after a moderator decision.

| Persisted label and API display text | Route on an authorized submission |
| --- | --- |
| `VERIFIED_UPRM_INSTITUTION` · Verified UPRM institution | Direct publication for a current, eligible faculty/office/department poster, including the first listing. A poster flag sends the draft to review. |
| `APPROVED_EXTERNAL_COMPANY` · Approved external company | Review for the first listing and all subsequent listings until the team defines graduation. Company approval and membership are prerequisites even for submission to review. |
| `VERIFIED_STUDENT_PROJECT` · Verified student project | Review on every submission by the eligible student team owner, including repeat submissions. |

`submit` locks the original poster's draft. For a potential direct publication, it reads the actual office/department, scoped institutional assignment and poster flag under shared row locks, then checks current publisher authorization before choosing the transition. Verified email, active account, account type, role, scope and deadline still apply. A contradictory stored label cannot grant access. All three labels pass through the existing `TrustLabel` display mapping. The feed card, office recent row and company active row render their own API item's `sourceLabel`. The mixed moderator API also returns it for reported listings and returns null for company applications. Its current UI displays pending companies only. #18 must derive the stored label from the authorized source when it creates drafts.

**When a flag wins.** V10 persists `users.listing_review_required` per individual poster, across their memberships. Confirming a violation through the existing HIDDEN → REMOVED moderator command sets the flag in the same transaction as removal and its audit event. V10 initializes the flag for posters with historical REMOVED listings. A report, temporary hide, rejection or clearance alone does not establish a confirmed violation. A later clearance on another listing does not reset the flag. This conservative mapping from confirmed violation to review is a branch decision for team review. #39 still needs a policy for independent flags, reinstatement authority and duration. Account suspension continues to deny submission.

**Company graduation remains open.** The proposal says to review the first listings until a set number have no confirmed violations. The live issue calls this “first N.” Neither specifies N, whether history belongs to the company, individual poster, or poster within that company, or which distinct reviewed listings qualify. Gabriel and the team should decide whether an audited LISTING_APPROVED counts once per listing, whether a later confirmed removal invalidates prior credit, and what resets eligibility. Approvals and removals are available as persisted events. This branch awards no graduation credit for them, raw submissions, renewals or concurrent drafts. Company direct publication remains disabled pending that decision; no threshold boundary is claimed.

The [#17 verification record](../testing/test-evidence.md#te-17) distinguishes persisted service coverage, API coverage, and rendered component tests.
