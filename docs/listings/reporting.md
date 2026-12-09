# Listing reports · #37 (historical alias #72)

## Intake and queue delivery

US10 lets a signed-in user report a suspicious listing for moderator review. On the #37 branch, active, email-verified users can open **Browse listings** from the dashboard and report any listing currently visible in discovery. Students can also report from their existing feed. The dialog accepts a reason of up to 500 characters. An empty or whitespace-only reason is invalid.

`POST /api/listings/{listingId}/reports` accepts a JSON body with a single required `reason` field. The server obtains the reporter from the authenticated session and enforces CSRF. It locks the listing, checks the reporter’s current account and reuses discovery’s publisher, status and deadline predicates. A first report on an unavailable listing returns 404. A successful insert or valid retry returns 204.

V8 enforces one lifetime report per listing and reporter. The first accepted reason and receipt time are retained. A valid retry after hiding or clearance acknowledges the original report without reopening it. A new reporter sees 404 once a listing is hidden. The report intake transaction uses the same listing lock as manual moderation.

The moderator’s **Review queue** includes pending company applications and one row per listing with open reports. **Reports** uses the same endpoint with `reportedOnly=true` to filter before pagination. Both pages show the organization or student-team name and listing source label. Queue statistics cover the full queue. The summary omits reporter identities and free text. The [#39 case workflow](moderation.md) adds pending and held listings to the queue and exposes report reasons to moderators.

<a id="auto-hide-proposal"></a>

## Auto-hide policy v1 · teammate review requested

Figure 4 and indicator I9 describe a temporary hold followed by moderator clearance or removal. On December 8, 2026, the requester authorized implementing the following rule on the #37 branch. Teammates should review the threshold, receipt-time eligibility, precise clearance scope and system attribution before integration.

1. **Threshold.** The third distinct open report hides a published, discoverable listing. Count each account once. The original poster may report but contributes no vote. The intake path verifies the account when it accepts the report. Later account changes do not rewrite that decision. There is no time window. Existing open reports from the verified intake path count when a fresh qualifying report arrives.
2. **Trigger.** A fresh qualifying insert evaluates the rule under the listing row lock. The third report, the shared PUBLISHED → HIDDEN transition, the audit event and the links to all contributing reports commit together. A concurrent new reporter who waits behind the hide sees an unavailable listing. A retry from a participating reporter receives 204. V12 leaves existing listings in their current states on upgrade.
3. **Audit.** LISTING_AUTO_HIDDEN has actor kind SYSTEM, a null user actor, LISTING target and listing UUID, event time, triggering report UUID, qualifying count, threshold (3) and policy version (1). V12 constrains those fields and preserves USER attribution on existing human actions. Reports retain their decision event ID after clearance. The event omits reporter identities and free text.
4. **Clearance and trust.** A successful moderator CLEAR resolves exactly the open reports linked to the automatic decision in the same transaction as the clearance audit. An unrelated open report stays available to reviewers. Three fresh qualifying accounts can trigger a later hold. If the listing expired while hidden, clearance returns CLOSED under the existing lifecycle contract. Hiding preserves company trust and the poster flag. Only the separate confirmed-violation REMOVE command resets the company’s credit and flags the poster.

[Local threshold, atomicity and concurrency evidence](../testing/test-evidence.md#te-20).
