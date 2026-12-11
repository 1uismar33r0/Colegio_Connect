# Listing lifecycle implementation plan

## Baseline and scope

On December 8, 2026, the fetched origin/main and live main both pointed to `0397d98f6316d74033941866d985c0acd391c9e0` (PR #139). The dedicated branch is `gabriel/issue-19-listing-lifecycle`. Existing worktrees, unpushed refs, live branches and PRs showed no other lifecycle writer. Merged #127 supplies the listing schema and read queries. Merged #128 consumes the read APIs. The team review on #127 covers that earlier change.

Live #19 and Table 17 name Gabriel as lifecycle lead, with Cristian supporting role checks and Luis supporting screens. The canonical issue has no GitHub assignee. Its historical alias #61 returned HTTP 410. #17, #18, #20, #21, #22, #37 and #39 were open. #21/#22 were assigned to Luis. The other issues were unassigned. #20 names Cristian as lead, despite the broad frontend role assigned to Luis. These observations record the backlog without changing assignments.

## Implementation sequence

The superseded #126 head was `1a90099b4cfabbc1406511b7fc7b81af0811dfa9`. #127 merged at `309ffa93b7403ae2269251374aeb73ad38e81b34`; #128 merged at `f0c4efe133d60e4fcc714838ee5fb43c4e1b76ea`. The existing authorization review covers [the #127 ownership model](https://github.com/1uismar33r0/Colegio_Connect/pull/127#issuecomment-6783519474). Local unpushed work covered earlier auth, UI, infrastructure and documentation. No unpublished #19 writer was found. GitHub returned 410 for the historical aliases #57/#59/#61/#62/#63/#64/#72/#73. The [traceability register](../../project/traceability.md) preserves their original mapping.

1. Exercise owner and moderator commands against persisted V6 rows. Serialize decisions on the listing, reuse the current publisher and moderator authorization contracts, and keep all administrative actions in the audit transaction.
2. Route submissions through server-side #17 policy, defaulting to review. Keep team submissions in review. Add the deadline sweep at the same instant boundary as discovery. Cover resubmission, renewal, terminal removal, report integration gaps and clearing after expiry.
3. Extend the V4 audit action constraint in a new migration. Regenerate the existing audit API contract and check the reader. Verify Figure 4 transitions, denials, contention, audit rollback and discovery against PostgreSQL, then run normal backend and frontend verification.
4. Record test revisions, the transition matrix and outstanding integrations. Deliver local commits and draft PR text for review. #18 draft/category writes, #20 publisher flow, #17 eligibility, #37 qualifying report intake and #39 moderator actions remain integration dependencies.

Sources include the [approved proposal](../../project/sources/approved-proposal.pdf) pp. 14–17, 21 and 24, [traceability](../../project/traceability.md), [authorization matrix](../../security/policy-matrix.md) and [live #19](https://github.com/1uismar33r0/Colegio_Connect/issues/19).
