# Open issue audit · December 11, 2026

Live GitHub returned 32 open issues and two open PRs before the privacy-test branch was pushed. Fetched main was `ee34ea5feb15210dac0ca6d394163e4b6dd7d0b1`. This snapshot supplements the dated entries and exact acceptance text in the [traceability register](traceability.md). The approved proposal's I7 requires zero private fields in unauthorized responses. The separate team-project consent target I11 needs its own fixtures and pair-programming evidence. No issue was closed in this audit.

| Issue / alias | Code or evidence on main unless specified | Remaining criterion or acceptance action |
| --- | --- | --- |
| 1 / 24 | Contribution workflow, templates and owners exist. GitHub returned `protected:false` and an empty effective rule list for main. | Enforce approval and passing checks, verify direct-push denial with authorized repository administration. |
| 2 / 27 | #107 and the CI workflow cover pushes, PRs, frontend, backend, image build and aggregate gate. | Required-check enforcement depends on #1. |
| 3 / 29 | Compose stack and frontend service (#113), recorded local rehearsals. | Confirm documented clean-machine startup against the current stack and team DoD. |
| 4 / 30 | Render staging and PostgreSQL evidence in #149, hosted HTTPS and dashboard checks. | Reconcile deployment revision, CPU/memory specification and main deployment procedure with acceptance. The hosted populated contact journey is outstanding. |
| 12 / 47 | #118 merged reusable authorization fixtures. Registration, authorization and listings tests use the harness. Contributor procedure in docs/gabriel/security. | Check teammate review evidence and closeout against AC1–2. Reimplementation would duplicate main. |
| 16 / 55 | Registration, approval decisions, audit, queue, publisher eligibility and notifications in main through #119, #120 and integrated company work. | Review the combined positive/negative publishing and audit evidence for sign-off. |
| 17 / 57 | #140 includes source labels, company trust threshold and flagged-poster override. #146/#147 display source in discovery. | Confirm C9 cases and labels on each required surface with team review. |
| 19 / 61 | #140 implements transitions, review, deadline closure and audit. Publisher actions integrated. | Reconcile each Figure 4 transition and administrative audit against the lifecycle evidence. |
| 20 / 62 | Company forms and #150 institutional publishing UI/API exist. | Verify permitted category matrix and edit, close and renew journeys for both publisher types. |
| 21 / 63 | #146 supplies detail and named I2 search/filter cases. | I3 requires measured p95 below 2 s and errors below 1% under #25 workload. |
| 22 / 64 | #147 contains URL-synchronized filters, detail, report entry, keyboard and axe cases (TE-26/27). | Match keyboard and critical/serious results to primary tasks and obtain sign-off. |
| 23 / 65 | V7 saved_listings and /api/me/activity count exist. UI labels save as pending. | Luis owns save/unsave/revisit endpoints, closed/hidden handling and all-six-category verification. #35 can test only the implemented count. |
| 25 / 66 | Main has a load-tests placeholder. A separate progress-report worktree carries preliminary evidence. | Deliver the one-command synthetic 5,000 listing / 1,000 user / 50 organization dataset and 25-VU discovery scenario with repeatable p95/error reporting. |
| 26 / 67 | No authenticated ZAP workflow in main CI. | Authorized periodic scan evidence, triage and Week 8 high/critical disposition remain open. |
| 28 / 68 | #147 adds Playwright axe and keyboard checks. TE-27 includes mock-backed browser results. | Track remaining primary workflows and Week 8 sign-off. |
| 31 / 69 | Company internship responses on main. #151 adds the other organization categories and offices. | Integrate after human review of the selected-field and contact boundary. |
| 33 / 70 | Original-poster check on main for companies, office path in #151. | Cross-organization denial exercised on branch. Issue-wide I7 and teammate review remain. Auto-close removed from #151. |
| 35 / 71 | Existing discovery/service tests on main. New serialized-response tests on test/issue-35-response-privacy, based on #152. | See [TE-31](../testing/test-evidence.md#te-31). Add saved-record routes when #23 lands, inventory remaining listing/user routes and obtain review. |
| 37 / 72 | Report intake, automatic hold and audit are on main through integrated commits despite closed #141. | Sign off the report-to-hide audit evidence and threshold policy in docs/listings/reporting.md. |
| 39 / 73 | Moderation queue, decisions, suspension and flags integrated before #145. | Verify audit coverage for every administrative action and decide remaining LIMITED semantics in docs/listings/moderation.md. |
| 40 / 74 | Verification, company decisions and application mail exist. | Map every required event to an executed delivery test, including team-interest requests and decisions. |
| 42 / 75 | CAPSTONE company drafts available. #151 permits student responses to calls. | End-to-end company-originated I10 journey following #151 integration. |
| 44 / 76 | #114 contains the isolated recovery procedure and timed multi-trial evidence below five minutes with matching checksums. | Confirm accepted environment and teammate review of recorded no-loss results. |
| 46 / 77 | #148 merged plan, consent form, task scripts and session record. | Peer review and advisor review of plan remain open. |
| 48 / 78 | Team schema and student-project discovery/lifecycle fixtures exist. | Deliver team membership and student publishing workflow with review and public privacy checks. |
| 50 / 79 | Team listings distinguished from organization applications. | Implement company-to-team interest, notification and pre-consent privacy after #48. |
| 52 / 80 | Organization application introductions exist. | Team-only accept/decline, accepted release and audit need #48/#50, named pair programming and separate teammate security review. |
| 54 / 81 | Broad backend and browser suites run in CI. | Trace each of 20 acceptance scenarios to evidence, complete missing workflows and verify zero unhandled server errors. |
| 56 / 82 | Local recovery evidence and CI exist. | Record I3, I14 and I16 against final environment and revisions. Depends on #25, #26 and #44. |
| 58 / 83 | Usability materials and baseline accessibility checks exist. | Run consented sessions, establish at least 80% task success, complete guide and accessibility sign-off. |
| 60 / 84 | Midterm evidence and separate progress-report worktree exist. | Complete and deliver final report, demo and presentation with dated evidence. |
| 129 | Existing moderator role service, account restrictions and company oversight. No secure invitation workflow on main. | Verification grants STUDENT. Under the user-confirmed policy moderators may later revoke and restore it with audit. Existing service rejects both. Directory, invitations, UI and negative tests remain subject to the live issue criteria. |

**Next implementation task.** Gabriel can implement the #25/#66 synthetic dataset and k6 discovery workload independently of Cristian's #151/#152 and Luis's #23 work. Inspect the preliminary progress-report measurements before selecting fixtures. Use the published query contract and capture p95 and error rate with dataset size, runtime, revision and environment.
