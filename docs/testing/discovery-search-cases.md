# Discovery search and filter cases (I2, #21 AC1)

**Frozen 2026-12-11** on `feat/issue-21-discovery-detail`. Indicator I2 requires "at least 18 predefined search and filter cases" that "return only matching records (100% correct)". The cases and fixture below are the authority for `TC-21-AC1`. The executable copy is `searchCases()` and `matrixFixture()` in [`DiscoveryFeedIntegrationTest`](../../backend/src/test/java/com/colegioconnect/listings/DiscoveryFeedIntegrationTest.java). If either copy changes, the other must change in the same commit, and the change needs team review.

The 18 queries and expected results are the ones Cristian approved on [PR #127](https://github.com/1uismar33r0/Colegio_Connect/pull/127#issuecomment-6783075535). This revision names them, runs each one as its own JUnit case, adds ineligible distractors, and checks pagination for every case.

## Fixture

The test clock is fixed at `2026-11-09T00:00:00Z`. Every listing is posted at `2026-11-08T00:00:00Z`, so the feed order (`posted_at DESC, id DESC`) is by ID descending. Listing *n* has UUID `new UUID(0, n)`: listing 1 is `00000000-0000-0000-0000-000000000001`, and distractor 101 is `…000000000065` (101 in hex). All data is synthetic.

**Eligible listings (1–7)**

| # | Title | Category | Owner | Trust label | Closes (UTC) |
| --- | --- | --- | --- | --- | --- |
| 1 | Quantum job | JOB | Alpha office | Verified UPRM institution | 2026-11-11T03:59:59Z (Nov 10, PR) |
| 2 | Internship | INTERNSHIP | Alpha office | Verified UPRM institution | 2026-11-11T04:00:00Z (Nov 11, PR) |
| 3 | Marine co-op | COOP | Beta office | Verified UPRM institution | 2026-11-12T00:00:00Z |
| 4 | Quantum research | RESEARCH_POSITION | Gamma company | Approved external company | 2026-11-10T12:00:00Z |
| 5 | Marine participation | RESEARCH_PARTICIPATION | Gamma company | Approved external company | 2026-11-11T03:00:00Z |
| 6 | Team capstone | CAPSTONE | Quantum team | Verified student project | 2026-11-10T18:00:00Z |
| 7 | Company job | JOB | Gamma company | Approved external company | 2026-11-12T00:00:00Z |

**Distractors (101–109).** Each one shares title words, a category, an owner or a deadline with the eligible rows, so a missing eligibility rule would make it show up in the results. Each fails exactly one rule:

| # | Title | Fails because |
| --- | --- | --- |
| 101 | Quantum hidden job | status HIDDEN |
| 102 | Marine co-op in review | status IN_REVIEW |
| 103 | Quantum draft capstone | status DRAFT |
| 104 | Marine closed research | status CLOSED |
| 105 | Quantum rejected job | status REJECTED |
| 106 | Quantum expired internship | closed before the test clock |
| 107 | Marine pending participation | owner company PENDING approval |
| 108 | Quantum suspended job | publisher account SUSPENDED |
| 109 | Marine roleless co-op | publisher holds no INSTITUTIONAL role for the office |

## Cases

Each case must return exactly the listed IDs, in order, with nothing else. The same query paged with `size=1` must reproduce the same sequence with no repeats or gaps. `{alpha}` and `{beta}` are the fixture's office IDs.

| ID | Query | Expected (in order) |
| --- | --- | --- |
| TC-21-AC1-01 | `category=JOB` | 7, 1 |
| TC-21-AC1-02 | `category=INTERNSHIP` | 2 |
| TC-21-AC1-03 | `category=COOP` | 3 |
| TC-21-AC1-04 | `category=RESEARCH_POSITION` | 4 |
| TC-21-AC1-05 | `category=RESEARCH_PARTICIPATION` | 5 |
| TC-21-AC1-06 | `category=CAPSTONE` | 6 |
| TC-21-AC1-07 | `sourceLabel=VERIFIED_UPRM_INSTITUTION` | 3, 2, 1 |
| TC-21-AC1-08 | `sourceLabel=APPROVED_EXTERNAL_COMPANY` | 7, 5, 4 |
| TC-21-AC1-09 | `sourceLabel=VERIFIED_STUDENT_PROJECT` | 6 |
| TC-21-AC1-10 | `organizationId={alpha}` | 2, 1 |
| TC-21-AC1-11 | `organizationId={beta}` | 3 |
| TC-21-AC1-12 | `deadlineOnOrBefore=2026-11-10` | 6, 5, 4, 1 |
| TC-21-AC1-13 | `deadlineOnOrBefore=2026-11-11` | 7, 6, 5, 4, 3, 2, 1 |
| TC-21-AC1-14 | `keyword=quantum` | 4, 1 |
| TC-21-AC1-15 | `keyword=marine` | 5, 3 |
| TC-21-AC1-16 | `category=JOB&sourceLabel=APPROVED_EXTERNAL_COMPANY` | 7 |
| TC-21-AC1-17 | `organizationId={alpha}&deadlineOnOrBefore=2026-11-10` | 1 |
| TC-21-AC1-18 | `keyword=marine&category=RESEARCH_PARTICIPATION&sourceLabel=APPROVED_EXTERNAL_COMPANY` | 5 |

Coverage: six categories (01–06), three trust labels (07–09), two organizations (10–11), two Puerto Rico deadline dates including the 03:59:59Z/04:00:00Z boundary (12–13), two keywords (14–15) and three combinations (16–18).

## What else the suite checks

Separate tests in the same class check that:

- the catalog has 18 unique IDs and queries;
- no distractor appears in the unfiltered feed;
- the Puerto Rico date boundary holds under UTC and Pacific/Honolulu server time zones;
- the 400 responses cover the deprecated alias and invalid filters;
- unauthenticated, suspended and eligibility-change cases are denied;
- listing detail matches its feed row and returns 404 for all nine distractors.

## Limits

This is a functional result on a fixed synthetic fixture through the HTTP layer (MockMvc) against PostgreSQL 18.6 (Testcontainers). It does not cover I3 performance (`TC-21-AC2`), the 5,000-listing workload, or the UI. The surefire XML report from each run is the assertion report. It lists the cases as `searchCaseReturnsOnlyMatchingRecordsInStableOrder(SearchCase)[n]`, where `[n]` is `TC-21-AC1-n`, because `searchCases()` streams in catalog order. Failure messages name the case ID directly. [TE-25](test-evidence.md#te-25) records the first run.
