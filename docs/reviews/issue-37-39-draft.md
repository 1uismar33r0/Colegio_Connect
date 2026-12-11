# Draft PR · Listing reports and moderator decisions (#37 and #39)

Proposed head `gabriel/issue-39-moderation`. Proposed base `gabriel/issue-19-listing-lifecycle` at `c5250f4` while PR #140 is in review. This comparison contains #37/#72 and #39/#73. Once #140 lands, verify the comparison against main and rerun checks if the base changes.

A verified user can report a discoverable listing once. The third eligible open report triggers a temporary hold. Moderators can review the listing and its reports, decide publication or a reported hold, and manage the poster’s restrictions. Both paths use the same lifecycle, listing lock and audit service.

## #37 acceptance · Reporting (#72)

- [x] **TC-37-AC1 · Report → hide is audited.** A third distinct verified reporter other than the original poster triggers one SYSTEM event. The listing leaves discovery as soon as the transaction commits.
- [x] The report dialog and moderator queue use persisted reports. Retries retain the first report. Concurrent reports and audit-write failure are covered by PostgreSQL tests.
- [ ] Teammate review of receipt-time eligibility, threshold, cohort clearance and SYSTEM attribution. [Report policy](https://github.com/1uismar33r0/Colegio_Connect/blob/gabriel/issue-39-moderation/docs/listings/reporting.md#auto-hide-proposal)

## #39 acceptance · Moderator tools (#73)

- [x] **TC-39-AC1 · Report → hide → clear/remove end to end (I9).** In Chrome with no office configured, a current listing returned to discovery after clearance, an expired listing closed, and a removed listing stayed out. Only the reports contributing to the automatic hold were cleared.
- [x] Pending listings support approve/reject. Reported listings support manual hide, clearance and confirmed removal through the existing lifecycle. Stale case decisions return 409 and require fresh review.
- [x] **TC-39-AC2 · Audit every administrative change exercised (I8).** Verified all eight human decisions and two automatic holds, including attribution, target and time. A confirmed removal flagged the poster. Flag clearance and suspension produced separate USER audit records. Suspension blocked an existing session and a fresh login.
- [ ] Team decision on a separate LIMITED account state. Which operations would remain available, who could impose or lift the restriction, and how would those changes be audited? [Account restriction contract](https://github.com/1uismar33r0/Colegio_Connect/blob/gabriel/issue-39-moderation/docs/listings/moderation.md#account-restrictions)

## Verification and review

- Backend passed 130 focused tests and all 223 tests in clean verification. Frontend passed 52 focused tests and all 186 tests, plus lint, typecheck, production build and formatting.
- OpenAPI and generated types include the moderator case and restriction endpoints. V13 preserves automatic hold links and closes outstanding reports on terminal removals. [Commands, revisions and Chrome evidence](https://github.com/1uismar33r0/Colegio_Connect/blob/gabriel/issue-39-moderation/docs/testing/test-evidence.md#te-21)
- Review #37 through `7b5e310` and #39’s implementation at `274fcc7`. The #39 slice starts immediately after #37. Suggested reviewers are Cristian for the authorization, migration and transaction boundaries, and Luis for the review and confirmation flows.
- [ ] Another team member reviews the change, including authorization. Hosted CI passes on the eventual PR head. Gabriel and the team own publication and merge.
