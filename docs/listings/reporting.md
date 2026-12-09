# Listing reports · #37 (historical alias #72)

## Intake and queue delivery

US10 lets a signed-in user report a suspicious listing for moderator review. On the #37 branch, active, email-verified users can open **Browse listings** from the dashboard and report any listing currently visible in discovery. Students can also report from their existing feed. The dialog accepts a reason of up to 500 characters. An empty or whitespace-only reason is invalid.

`POST /api/listings/{listingId}/reports` accepts a JSON body with a single required `reason` field. The server obtains the reporter from the authenticated session and enforces CSRF. It locks the listing, checks the reporter’s current account and reuses discovery’s publisher, status and deadline predicates. A first report on an unavailable listing returns 404. A successful insert or valid retry returns 204.

V8 already enforces one lifetime report per listing and reporter. The first accepted reason and receipt time are retained. A retry after hiding or clearance acknowledges the original report without reopening it. Other users can report the same listing. Reporting alone leaves the listing state, discovery eligibility, company trust and poster flags intact.

The moderator’s **Review queue** includes pending company applications and one row per listing with open reports. **Reports** uses the same endpoint with `reportedOnly=true` to filter before pagination. Both pages show the organization or student-team name and listing source label. Queue statistics cover the full queue. The summary omits reporter identities and free text under the existing privacy contract. #39 owns the restricted case details, decisions and resolution of reports.

<a id="auto-hide-proposal"></a>

## Proposed auto-hide rule · awaiting team approval

The approved proposal’s Figure 4 and indicator I9 describe hiding and clearance. Issue #37 requires a threshold. The proposal, decision register, lifecycle plan, canonical #37/#39 discussions and PR #140 supplied no approved number or system audit attribution as of December 8, 2026. The following proposal is inactive.

1. **Threshold.** Hide a currently discoverable listing when it has at least **three open reports from three distinct accounts other than its original poster**. Count eligibility at receipt. Use no time window. Two independent reports keep the listing visible while moderators can already review it. The third places it on temporary hold. A confirmed violation remains a separate moderator decision.
2. **Trigger and concurrency.** Evaluate only after a new report is inserted, in the transaction holding the listing lock. Include existing qualifying open reports when counting. Do not sweep older listings on rollout. Reuse the lifecycle’s PUBLISHED → HIDDEN transition. A retry, a cleared report or an already hidden listing cannot produce another transition. A #39 clearance should resolve all open reports used for that decision under the same lock. Later distinct reporters can start a fresh count.
3. **Audit attribution.** Extend the existing audit service and schema with an explicit SYSTEM actor kind. Only system events may have a null user actor. Record one LISTING_AUTO_HIDDEN event with the listing ID, timestamp, triggering report ID, qualifying count, threshold and policy version. Preserve human attribution for manual actions. Keep report text and reporter identity out of the audit payload. Report insertion, threshold evaluation, hiding and audit must commit or roll back together.
4. **Acceptance after approval.** Test two versus three reports, retries, simultaneous independent third/fourth reports, and a race with manual moderation. Verify one transition, one cause-bearing audit event, removal from discovery, rollback on audit failure and fresh counts after clearance. These checks require the approved implementation. Current evidence covers intake and queue delivery. [TE-19](../testing/test-evidence.md#te-19)
