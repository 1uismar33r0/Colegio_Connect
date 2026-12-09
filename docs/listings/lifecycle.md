# Listing lifecycle and source review · #19/#61 and #17/#57

Figure 4 on page 17 of the [approved proposal](../project/sources/approved-proposal.pdf) begins with draft creation and ends at removal. Table 9 on page 14 governs the submission decision. The [baseline and plan](../superpowers/plans/2026-12-08-issue-19-lifecycle.md) records the live backlog and reviewed read foundations.

## Service contract

Call the Spring-managed `ListingLifecycleService` inside the backend. Supply the authenticated principal's UUID as `actorId` and the persisted listing UUID. Each command returns the committed destination on a standalone invocation and joins an enclosing caller transaction. #18 can create or edit a draft, validate category fields and call `submit` in one transaction. #20 still owns the publisher UI. The [#39 moderator workflow](moderation.md) calls this service through authenticated, CSRF-protected endpoints.

| Starting state | Service call or trigger | Result | Authorization and audit effect |
| --- | --- | --- | --- |
| DRAFT | `submit(actorId, listingId)` | IN_REVIEW | Eligible owner requiring review under the [source policy](#source-policy). |
| DRAFT | Same call, direct publication permitted | PUBLISHED | Eligible unflagged institution or trusted company poster and a future deadline. |
| IN_REVIEW | `moderate(actorId, listingId, APPROVE)` | PUBLISHED | Current moderator and eligible publisher, future deadline. Records LISTING_APPROVED. |
| IN_REVIEW | `moderate(..., REJECT)` | REJECTED | Current moderator. Records LISTING_REJECTED. |
| REJECTED | `reopenDraft(actorId, listingId)` | DRAFT | Eligible owner. #18 can edit and call the normal submit path again. |
| PUBLISHED | `close(actorId, listingId)` or `closeExpired()` | CLOSED | Eligible owner, or server sweep at/past deadline. |
| CLOSED | `renew(actorId, listingId, newDeadline)` | PUBLISHED | Eligible owner, with a future replacement deadline. |
| PUBLISHED | `moderate(..., HIDE)` or the [#37 threshold](reporting.md#auto-hide-proposal) | HIDDEN | Manual hide records LISTING_HIDDEN for the moderator. Automatic hide records LISTING_AUTO_HIDDEN for SYSTEM with its report cause. |
| HIDDEN, future deadline | `moderate(..., CLEAR)` | PUBLISHED | Current moderator and eligible publisher. Records LISTING_CLEARED. |
| HIDDEN, deadline reached or passed | `moderate(..., CLEAR)` | CLOSED | Current moderator. Applies the clearance and deadline edges atomically. Records one LISTING_CLEARED. |
| HIDDEN | `moderate(..., REMOVE)` | REMOVED | Current moderator confirms a violation. Records LISTING_REMOVED. |
| REMOVED | Any command | Terminal | All outgoing transitions conflict. |

Owner commands and expiry create no administrative audit events. The mandatory-transaction audit service records the action, LISTING target, listing UUID and time. Manual actions identify the moderator. An automatic hold identifies SYSTEM and includes the [report decision](reporting.md#auto-hide-proposal). A failed audit insert rolls back the listing update.

## Ownership, trust and time

**Approved ownership scope for #19.** Owner commands require the original poster and current authorization for the recorded organization or team. Colleagues retain their scoped dashboard access. When the original poster loses access, neither that person nor a colleague or successor can submit, reopen, close or renew the listing. The feed excludes it and the expiry job and authorized moderators can still act. Listing reassignment is a follow-up. It needs explicit authority, attribution and revalidation of the receiving poster.

**Expired clearance.** Figure 4 shows HIDDEN → PUBLISHED for clearance and PUBLISHED → CLOSED at the deadline. The service resolves both under one lock. Clearing an expired hidden listing returns CLOSED even after its poster departs. Both dates are preserved, discovery stays empty, and one LISTING_CLEARED event records the moderator, listing and time. A failed audit write leaves the listing HIDDEN. The #39 screen displays the committed state.

Figure 2 distinguishes the organization that owns a listing from its individual poster. With V6, the owner commands require the recorded publisher and current rights in that specific organization or team. An institutional publisher needs an active, verified UPRM account and the institutional role in the office or department. A company publisher needs an active, verified external account, the company role in the approved company, and a permitted category (job, internship, COOP or capstone). A student project needs the active, verified UPRM student with a current global student role who owns the recorded team. #48 can extend the team membership contract. Moderation requires the active, verified UPRM account with a persisted global MODERATOR role. Hiding, rejection and removal remain available to moderators when a publisher loses eligibility.

The [#37 report contract](reporting.md) defines automatic hiding and clearance of the reports used for that decision. The [#39 case workflow](moderation.md) covers manual decisions and account restrictions.

The UTC job runs once per minute by default. `app.listings.close-cron` accepts a Spring cron expression or `-` to disable scheduling. Discovery immediately excludes deadlines equal to or earlier than the shared clock, even between sweeps. PostgreSQL stores microseconds. On renewal the service truncates a supplied instant to that precision before comparing it with the clock. First publication fills `posted_at`; renewal and clearance preserve an existing publication time. Clearance preserves the deadline. A hidden row missing its deadline cannot be republished. Every interactive command locks its listing before applying the Figure 4 edge. The expiry update includes both the current status and the deadline in its predicate so a competing update is rechecked by PostgreSQL.

Owner commands scope the lookup to the authenticated poster and return 403 for a missing or inaccessible listing. Moderation checks entitlements before lookup and again after acquiring the lock. Only an authorized moderator gets 404 for a missing listing. A disallowed edge or unusable publication deadline returns 409. A missing moderation action on an authorized command is 400. See [test evidence](../testing/test-evidence.md#te-16) for the verified revision and open acceptance criteria.

## Source policy

Table 9 (p. 14) gives the source-specific rules. Figure 4 (p. 17) supplies the two draft submission edges. C9 (pp. 20, 26) ties limited moderation capacity to lifecycle tests. The existing discovery query excludes every in-review listing. A source badge identifies who posted an opportunity and remains the same after a moderator decision.

| Persisted label and API display text | Route on an authorized submission |
| --- | --- |
| `VERIFIED_UPRM_INSTITUTION` · Verified UPRM institution | Direct publication for a current, eligible faculty/office/department poster, including the first listing. A poster flag sends the draft to review. |
| `APPROVED_EXTERNAL_COMPANY` · Approved external company | Review until three distinct company listings have been approved and published through moderation since the most recent confirmed violation. Subsequent eligible, unflagged posters for that company can publish directly. |
| `VERIFIED_STUDENT_PROJECT` · Verified student project | Review on every submission by the eligible student team owner, including repeat submissions. |

`submit` locks the original poster’s draft. For an organization listing it reads the organization, scoped membership and poster flag under shared row locks, then rechecks publisher authorization. Verified email, active account, account type, role, scope, category and publication deadline still apply. All three labels use the existing `TrustLabel` display mapping. The feed card, office recent row and company active row render their own API item's `sourceLabel`. The mixed moderator API returns it for reported listings and null for company applications. #18 must derive the stored label from the authorized source when creating drafts.

**Poster flags.** Confirming a violation via HIDDEN → REMOVED flags the recorded poster across memberships, clears the owning company’s current credit, and records LISTING_REMOVED in the same transaction. Reports, hides and listing clearances have no effect on credit or flag. Company recovery does not reinstate the individual. An active, verified UPRM moderator with the global role can call `clearPosterFlag(actorId, posterId)`. It clears an active flag and records POSTER_FLAG_CLEARED with the moderator and USER target in one transaction. Repeating clearance returns 409. The [Accounts screen](moderation.md#account-restrictions) calls this service.

**Company history.** The team approved three distinct moderated publications per approved company. The third listing enters review and earns its credit only when APPROVE successfully publishes it. Submissions already in review stay there. Rejection, reopening, resubmission, renewal and direct publication earn no credit. After a removal, three fresh approvals restore the company’s eligibility. A flag always takes precedence. V11 stores one credit per listing and indexes the company. Submission reads credit after acquiring its shared organization lock. Approvals and removals take a conflicting organization lock, so a waiting command sees the preceding committed decision. Publication, credit changes and moderator audit commit or roll back together.

On upgrade, V11 restores distinct, audited moderated publications strictly later than the last recorded company removal. An undated legacy removal prevents reconstruction of that company’s older credits. Its next three qualifying approvals establish fresh trust.

See [TE-17](../testing/test-evidence.md#te-17) for the initial label and submission coverage and [TE-18](../testing/test-evidence.md#te-18) for the approved policy and combined verification.
