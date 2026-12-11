# Moderator decisions · #39 (historical alias #73)

Moderators use **Review queue** for pending listings, reported listings and holds. **Reports** filters to listings with open reports. Each listing appears once. Company approval remains with #16. A case shows the title, summary, deadline, current state and open report reasons. Reports contributing to the current hold are marked. The queue summary omits report text, and the case omits reporter identifiers. Moderators can follow **Review poster account** to inspect the publisher’s restrictions.

## Listing decisions

| State presented | Moderator decision | Committed outcome |
| --- | --- | --- |
| In review | Approve or reject | Approval checks publisher eligibility and deadline before publishing. Rejection returns the listing to the existing rejection workflow. |
| Published with open reports | Hide | The listing leaves discovery. The open reports in the reviewed case are linked to the moderator’s hide event. |
| Hidden | Clear hold | Only the contributing open reports become CLEARED. Eligible listings return to discovery. An expired listing becomes CLOSED even if its poster subsequently lost access. |
| Hidden | Confirm violation and remove | The listing becomes REMOVED. Remaining open reports become RESOLVED because the listing has reached its terminal state. The confirmed violation flags the poster and resets credit for the affected company. |

[Figure 4 lifecycle and company trust](lifecycle.md) and the [automatic hold policy](reporting.md#auto-hide-proposal) govern those outcomes. V13 retains V12 decision links, supports manual holds, and marks open reports on previously removed listings resolved. An unrelated open report survives automatic clearance. A later manual decision may review it separately.

The moderator client reads `GET /api/admin/listings/{id}/moderation`. It sends the selected `action` and the returned `revision` to `POST` on the same path. Report intake and decisions share the listing row lock. The server checks the case revision under that lock, then delegates to the lifecycle service. A changed report set, intervening decision, or case that has left the queue returns 409. The client reloads the case and requires a fresh confirmation. Each successful change commits its USER audit event with the listing and report changes.

## Account restrictions

**Accounts** reads and updates `/api/admin/accounts/{id}/restrictions`. All case and account endpoints require an active, verified UPRM member with the current global MODERATOR role. Writes require CSRF. An office or department membership is unnecessary.

- **Suspend account** sets an active account to SUSPENDED and records ACCOUNT_SUSPENDED. Existing sessions fail on their next protected request, and fresh sign-ins are denied. Duplicate suspension returns 409. Self-suspension is rejected, consistent with the existing protection against revoking one’s own moderator access.
- **Clear poster flag** uses the existing audited clearance service. It clears review-required status across that poster’s memberships. Suspension and company trust are independent. Clearing the flag restores only the publishing eligibility the poster otherwise has.

**Team decision requested.** Which operations would a distinct LIMITED account retain (sign in, browse, report, respond, publish, act for a team or company)? Who can impose and lift it, for how long, and what audit action records each change? The approved proposal, #39 discussion and inspected decision records define suspension and poster review, but supply no capability matrix for LIMITED. The API exposes the two defined actions above.

[Local Chrome, PostgreSQL and regression evidence](../testing/test-evidence.md#te-21).
