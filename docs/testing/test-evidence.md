# Test and verification evidence

**December 11, 2026 - #25/#66.** The [discovery performance record](../results/2026-12-11-discovery.md) gives the exact source revision, dataset integrity checks, workload, raw k6 results and CPU/memory samples.

The original documentation baseline dates to October 26. Each subsequent test record identifies the revision, environment and limits of its verification.

Results use **Pass**, **Fail**, **Blocked**, or **Not run**. A Pass applies only to the stated procedure and expected result. It does not accept the corresponding feature or proposal indicator. Engineering/acceptance states and all 67 exact issue criteria are maintained in [traceability.md](../project/traceability.md). There is no evidence that any complete I1–I17 target has been accepted.

## Evidence register

<a id="te-38"></a>

### TE-38 - Live publishing, accessibility and demo rehearsal (#20/#62, #22/#64, #28/#68, #42/#75)

December 13, 2026. [Runner](../../scripts/testing/publisher-demo.mjs) at `e65a31e316f2e893f870213502e3a49340f3df08`. Windows, PowerShell 7, Java 25, Node 24, Chromium 160.0.8195.19, disposable PostgreSQL 18.6 and Mailpit. The main application was `13f7c85` built in the #161 checkout with only a test change at verification time. The RC application was `00fb913`. The local runner uses actual Spring sessions, CSRF and browser forms. Synthetic accounts, roles, approved company, department and baseline listing are seeded in the isolated test database. Moderator approval uses the authenticated API. The [interactive demo](../release-checklist.md) uses only the department fixture.

Build the target checkout with Maven `package` in backend and `npm ci`, `npm run build`, `npx playwright install chromium` in frontend. From the RC root run the following with Java 25 selected. Adjust the second checkout path to the local main build.

```powershell
pwsh -NoProfile -File scripts/testing/sponsorship-chrome.ps1 -Publishing -ApplicationRoot ../privacy157
pwsh -NoProfile -File scripts/testing/sponsorship-chrome.ps1 -Publishing
pwsh -NoProfile -File scripts/testing/sponsorship-chrome.ps1
```

- **After #160**, December 13, 2026, same environment and runner with `-Publishing -ApplicationRoot ../final-main` on clean main `ef184c3529476dd531f9969d6cafc9d5bde93b95`. All 57 OpenAPI paths matched, all ten publishing journeys, keyboard and focus path, I10 and restart row comparison passed. Six live axe scans reported no violations. Human keyboard and assistive technology review remains open.
- **Both builds** matched their live OpenAPI snapshots (42 main and 58 RC paths, server URL normalized). All ten combinations passed browser draft, edit, submit, close, renew and student detail checks. Company capstone, job and internship entered review and were inaccessible until approval. The fourth company listing, co-op, published directly. Institutional capstone, job, internship, co-op, research position and research participation published directly. Closed details returned 404. Renewed details showed the edited scope and expected source label.
- **I10** passed on both builds. A student with two profile fields chose only study area for a company capstone call. The publisher received one response without email or unselected level. Both addresses appeared only after a contact request and acceptance. Withdrawal emptied the publisher list. This result does not cover team consent.
- **I15** results and remaining manual work are in the [accessibility log](accessibility/results-log.md). The additional RC rehearsal passed the [22 local cases](2026-12-13-acceptance.md), including pending-only sponsorship and separate notices. Backend restart and full fixture row comparison passed in 5.286 seconds on main and 5.324 seconds on the RC publishing run. No hosted test or new load benchmark.
- **US2 without fixtures** passed on [#163 at 755b0c8](https://github.com/1uismar33r0/Colegio_Connect/pull/163#issuecomment-7686792971). Run the launcher interactively. A redirected stop command was consumed during Compose startup in a separate launcher check. The empty test stack was removed manually.
- **Demo launcher** verified on a fresh Compose stack. Pressing Enter before verification did not activate a moderator. Two synthetic users registered through the UI, verified via Mailpit, and the moderator granted an institutional role through Accounts. The first run exposed a health-check race after restart. The final launcher waits for UP and checks the grant. Stopping removed the temporary volume. The first publishing assertion used an enum instead of the displayed source string. Only the test expectation changed.

<a id="te-37"></a>

### TE-37 - Local acceptance and passive security checks (#26/#67, #54/#81)

[December 13 local rehearsal](2026-12-13-acceptance.md) maps I1-I17 to results, findings and remaining gates on `gabriel/26-54-local-verification`. No deployed or paired decision result is claimed.

<a id="te-39"></a>

### TE-39 - Publisher profiles and sponsorship rehearsal (#16, #18, #52/#80)

December 13, 2026. Local combined branch `integration/dec13-pair-prep`, Windows, Java 25, PostgreSQL 18.6, Mailpit and synthetic accounts. At `652c786`, 326 backend and 23 mocked Chromium tests passed. After resetting preview choices per request, `88eb3da` passed 261 frontend tests, build, lint, formatting and type regeneration.

With the packaged backend, built frontend, Chromium and Docker, run `pwsh -NoProfile -File scripts/testing/sponsorship-chrome.ps1` from the repository root. The [runner](../../scripts/testing/sponsorship-chrome.ps1) at `dcb1a05` matched 58 API paths. Two students registered, verified, joined a team and submitted a project. Seeded moderator, company and office accounts exercised review, offers, profiles and scoped navigation. Two individual notifications arrived. Four axe scans and pending receipt privacy, duplicate, suspension, revocation, removal, hiding and closure checks passed.

The separate [pairing contract](sponsorship-consent.md) ran five proposed HTTP tests. Four failed and the concurrent case errored on missing handlers. No human pairing, decision, contact disclosure, decision notification or hosted email verification occurred.


<a id="te-36"></a>

### TE-36 - Moderator-created UPRM offices and departments (#162, US2)

**Revision and scope.** December 13, 2026, branch `feat/office-organizations`, first committed on main `13f7c85` and then merged with main `ef184c3` (after #158, #160 and #161). The results below are from the merged tree. Tracked in #162. It closes a gap found while rehearsing the core flows: an institutional role assignment needs an office organization ID, but offices could only be created with SQL. The proposal's access model keeps offices and departments as separate organization records with members that an administrator assigns (US2), so this adds no scope.

- `GET /api/admin/organizations/offices` lists approved `UPRM_OFFICE` and `UPRM_DEPARTMENT` records by name, with their current institutional member count.
- `POST /api/admin/organizations/offices` creates one record. The record is approved on creation and audited as `ORGANIZATION_CREATED` (migration V23 adds the action to `ck_audit_log_action`). Creating a record grants nobody access.
- Names are trimmed and their internal spaces collapsed, and must be 2 to 255 characters long. `EXTERNAL_COMPANY` is refused, because companies register and are approved. A name that matches an existing office or department, ignoring case and spacing, returns 409. Creation runs under a transaction-scoped advisory lock and rechecks the moderator role inside it.
- In the frontend, **Moderation → Organizations** now has an offices table (name, type, members, organization ID) and a create form above the existing company oversight. The audit log shows the new action.

**Environment.** As in TE-30: Windows 11 without a host JDK, `eclipse-temurin:25-jdk` with the Maven Wrapper and Testcontainers PostgreSQL 18.6, Node 24.16.0 and Playwright Chromium. All data was synthetic.

**Results.**

- **Focused backend run.** `OfficeOrganizationIntegrationTest` passed **6/6**:
  - create an office and a department: 201, `APPROVED` in the database, both listed, one audit row each with the moderator as actor, and nothing added to the pending-company queue;
  - a created office receives an institutional member (201), shows one member, and that member's office overview returns 200;
  - blank, one-character and 256-character names, a company type, an unknown type and a missing type return 400; case- and spacing-only duplicates return 409; nothing else is written;
  - four concurrent creations of one name return exactly one 201 and three 409, leaving one row;
  - anonymous 401; student, office member and company representative 403 on both methods; missing CSRF 403; a revoked and then a suspended moderator session 403; no audit rows;
  - the service itself returns 403 for an account without the moderator role.
- `FlywayUpgradeIntegrationTest` now expects V23 and passed 3/3. `RoleAssignmentIntegrationTest` passed 16/16.
- **Mutation checks.** In throwaway container copies: removing `@PreAuthorize` failed the denial test (200 instead of 403); removing the advisory lock failed the concurrency test; disabling the in-lock moderator recheck failed the service test. The working tree was not changed.
- **Full backend suite.** `./mvnw --batch-mode verify` passed **327/327** on the merged tree, with no failures, errors or skips, and `BUILD SUCCESS`.
- **OpenAPI.** The generated document differs from the committed one only by the offices path (operation IDs `listOfficeOrganizations`, `createOfficeOrganization`), the `OfficeRequest` and `OfficeResponse` schemas, and `ORGANIZATION_CREATED` in the audit action enum. The server URL stays `http://localhost:8080`. `schema.d.ts` was regenerated.
- **Frontend.** Lint, `prettier --check --end-of-line auto`, typecheck and build passed. `vitest run` passed **252 tests in 29 files**, including six new Organizations cases: the table beside company oversight, the empty state, creation with a normalized name, an announced ID and a reloaded list, client-side validation with focus, a server 409, and axe.
- **Playwright.** **24/24 passed**, including a new axe page state for Moderation → Organizations.

**Limits.** A Pass applies to this procedure only. Offices cannot yet be renamed or removed. Teammate review, the pair review of this authorization code, and CI on PR #163 are pending. The migration was renumbered from V20 to V23 after #158 and #160 merged V20–V22; V23 keeps every action allowed by V22 and adds `ORGANIZATION_CREATED`.
<a id="te-35"></a>

### TE-35 - Express Interest (#50/#79)

December 13, 2026. Windows, Java 25, PostgreSQL 18.6, Chromium and Mailpit. Synthetic accounts. Feature `a5c13ca` passed 301 backend, 225 frontend and 20 mocked browser tests. Combined `2586b2e` (V20 through V22) passed 321 backend, 246 frontend and 23 mocked browser tests. Build, lint, formatting and type regeneration passed. The eight focused tests including forged consent passed at `7633d10` and combined `61415d3`. The combined live contract matched 57 paths after normalizing the local server address.

Live on both builds, two verified students formed a team and a seeded moderator approved their project. A seeded approved company submitted support. Both students saw the pending request and each received one separate email. Duplicate submission sent no extra mail. Receipt allowlists, unrelated users, removal, suspension, role revocation, hidden and closed projects passed. Provider failure was simulated. Requests persist and remaining deliveries continue, with no automatic retry or hosted delivery claim.

Proposed limits pending review are one request per organization/project, five per rolling hour and twenty per rolling day across representatives. Decisions and disclosure remain [unimplemented](sponsorship-consent.md).

<a id="te-34"></a>

### TE-34 - Student project publishing (#48/#78)

December 13, 2026. Windows, Java 25, PostgreSQL 18.6, Mailpit and Chromium. Synthetic data only. Local `gabriel/local-48` at `b678cdd` passed 220 frontend tests, 20 mocked browser tests, lint, build and API type regeneration. Of 294 backend tests, only the V19 upgrade expectation failed. At `c791f81` the corrected V21 upgrade and project suites passed 8/8.

Live combined rehearsal `438272a` with V20 and V21 passed 314 backend tests, 241 frontend tests and 23 mocked Chromium tests. Build, lint and type regeneration passed for the 54-path contract. Register and verify two students, create a team, withdraw and repeat an invitation, join by alias, reject a contact-bearing draft, edit, submit and approve with a separate moderator. An approved company saw support needs only after review. Removal ended member access and closing ended discovery. Moderator and company fixtures were seeded. The serialized feed, detail and saved project checks passed, including hidden content.

The V6 owner manages publishing. A membership row with no alias is an invitation, never consent. Invitations appear in the app. Free text still needs human review for disguised contact information. #50 should target the discoverable listing ID and notify eligible owners and accepted members. #52 needs paired decisions and a separate security review before any contact release. No sponsorship consent or hosted delivery was tested.

### December 13 local integration check

Windows, Java 25, PostgreSQL 18.6, Mailpit, synthetic users. Local `3032ce44cc98200361126c2cb7340b4267c86cb4` includes #153, #156, #157, #158 and #159 over `aa03bf1`. Pass for frontend build, lint, 237 unit and 23 mocked Chromium tests. The unchanged backend at `83ba6c2bd4e2211e209b89e8b9aee4167d106044` passed 308 tests including nine privacy cases. All 45 live OpenAPI paths and components matched the contract.

Live checks passed for student revocation (saved reads and deletion denied in the same session), restoration with the save intact, and office and company responses (selected fields only, foreign listing denied). A 20-card feed made 20 saved-state requests. Last response followed feed completion by 42, 34 and 34 ms locally. No hosted latency or email claim. Setting both local mail host properties in [environment](../environment.md) removed the Windows SMTP delay in the response check.

<a id="te-33"></a>

### TE-33 - Moderator accounts (#129, #10/#43)

December 13, 2026. Local Windows branch `gabriel/129-accounts`, code `191d01da608ef6422ce1d153cbaec7891165dd74` on main `aa03bf1`. Synthetic accounts only.

- Java 25, PostgreSQL 18.6 Testcontainers. Maven wrapper `clean verify` passed 292/292. The full test rerun with repeat-verification and pending-office checks passed 292/292. After narrowing the OpenAPI role enum, focused verification of registration, assignments and dashboard contract passed 33/33. Coverage includes live session denials, audit entries, company isolation, pagination, CSRF, duplicate invitations and mail failure rollback.
- Node 24. Vitest passed 221/221 and mock-backed Playwright passed 20/20. Lint, typecheck, Prettier with automatic line endings, production build, Compose configuration and regenerated API type comparison passed.
- Production frontend on local Spring with Mailpit and disposable PostgreSQL. A seeded moderator sent an invitation. The recipient registered and verified. Chromium confirmed a 390px account view without page overflow, immediate student and moderator changes, office grant, publication, discovery and office revocation. Company approval enabled drafting and rejection blocked it. Both decisions appeared in email and audit. The local harness used temporary ports and a seeded office.
- Hosted email is unverified. Security review and hosted checks are required before integration.

<a id="te-31"></a>

### TE-31 — Serialized privacy responses and stacked PR review

#### December 14, 2026 - Final inventory through #164

[Main CI on 38bcdf7](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/49209069428) passed 328 backend and 24 browser tests, including ten privacy and six office organization tests. [Cristian reviewed #164](https://github.com/1uismar33r0/Colegio_Connect/pull/164#issuecomment-7687038751). Add #163's `GET /api/admin/organizations/offices` to the 32 GETs below. Its moderator-only projection has organization ID, name, type and member count. [OfficeOrganizationIntegrationTest](../../backend/src/test/java/com/colegioconnect/organizations/OfficeOrganizationIntegrationTest.java) checks listing, counts, anonymous 401 and 403 for students, institutional members and company representatives. No student roster is returned.

#### December 13, 2026 - Project privacy after #160

The [reviewed #161 suite](https://github.com/1uismar33r0/Colegio_Connect/pull/161#issuecomment-7686595512) passed on [main after #160](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/49205871962). The contract on `ef184c3529476dd531f9969d6cafc9d5bde93b95` has 57 paths, 67 operations and 32 GETs. Add these four reads to the 28 below.

| Additional GET routes under `/api` | Checks |
| --- | --- |
| `student/teams`, `company/interests/organizations` | Only the membership ID and alias appear for teammates. Check the project keys, absence of account IDs and emails, company denial and the sponsor ID/name projection. The same project must expose no team identifiers or alias in discovery, detail or saved listings, including after hiding. |
| `student/interests`, `company/interests` | [InterestIntegrationTest](../../backend/src/test/java/com/colegioconnect/listings/InterestIntegrationTest.java) checks exact receipt keys, private markers, membership loss and no premature decision. |

Windows, Temurin 25.0.5.1, Maven 3.10.2 and disposable PostgreSQL with synthetic accounts. On that main revision with test blob `da49d88bc86a2117a92843a58e10c572fb411de5`, run Maven `-o -B -Dtest=PrivacyResponseIntegrationTest,InterestIntegrationTest,TeamPublishingIntegrationTest test` from backend. All 23 passed (10 privacy, eight interest, five publishing), no skips or forbidden markers. No sponsorship decision or contact release was exercised.

#### December 13, 2026 - After #157

On main `13f7c85db75575fa62c5e6575b1ada7aacca9977` with only the expanded test from `8f41594` (Git blob `b4d5d96`), Maven 3.10.2 `-o -B verify` in backend passed 305 tests, zero failures, errors or skips. Windows, Temurin 25.0.5.1, PostgreSQL 18.6 Testcontainers and synthetic accounts. All nine privacy cases passed, including four publisher and consent combinations, three saved-listing visibility states and two identity and scope checks. The seven saved-listing tests also passed. No forbidden marker appeared in the checked projections.

After #158 landed on `c5246280c81924a81c3df6394e2e2e58b65e2e9f`, the suite added the RC checks for the new account detail and office options. In the same environment, run Maven `-o -B -Dtest=PrivacyResponseIntegrationTest,RoleAssignmentIntegrationTest,SavedListingIntegrationTest,RegistrationIntegrationTest,DashboardOpenApiIntegrationTest test`. All 49 passed with no errors or skips, including all nine privacy cases, 19 role checks and seven saved-listing cases.

**Response inventory.** The [contract](../../frontend/openapi/openapi.json) has 45 paths and 53 operations. Of 28 GETs, CSRF has no response body. The other 27 are grouped below under `/api`. The [suite](../../backend/src/test/java/com/colegioconnect/listings/PrivacyResponseIntegrationTest.java) also checks login, writes and failure paths. Other mutations return identifiers, status, empty bodies or administrative projections covered by the role and moderation suites.

| GET routes | Checks |
| --- | --- |
| `listings/feed`, `listings/{id}/details`, `me/activity` | Public keys, search, tags, private markers and activity counts |
| `me/saved-listings` and `/{listingId}` beneath it | Exact envelope and state, nested feed allowlist, real PUT/DELETE, CSRF, anonymous and nonstudent denial, spoofed user ID, cross-user isolation, metadata only for hidden, closed and removed listings |
| `auth/me`, `student/application-profile`, `student/applications` | Caller identity, private profile isolation, selected fields and consent |
| Both `company` and `institution` listing collections, their `/{listing}/applicants` collections and `/{id}` details, `company/dashboard`, `institution/overview` | Publisher scope, unrelated student markers, receipt allowlists and ownership denials. #154 resolved the earlier route and aggregate findings. |
| Under `admin`, `users`, `users/{id}`, `users/offices`, `role-assignments`, `accounts/{id}/restrictions`, `companies`, `companies/{id}/listings`, `listings/{id}/moderation`, `review-queue`, `organizations/pending`, `audit-events` | Anonymous and student denials, moderator reads screened for unrelated private values. Audit actor and target IDs are legitimate. These are marker checks, not exhaustive field allowlists. |

#154 and #151 received human security review. #159 connected both response tabs. The follow-up above covers #161 and the routes added by #160. No team contact release is covered here.

#### Historical baseline before #157

**December 11, 2026.** Fetched main `ee34ea5feb15210dac0ca6d394163e4b6dd7d0b1` includes #144 (merge `f83b3d462bfe0ee076a25f979ef63b5727df663e`) and #150. PR #151 head `304e2d4211e6599d990679b67fc53e1817d10b85` is the sole parent of #152 head `9ceb49ef944a4cd37b5eb0d8c053987b79bd0961`. Both had four successful hosted jobs and zero submitted teammate reviews at inspection. The tests are on `test/issue-35-response-privacy` at `d071d527bddc273ae9e2704a1fb5c59b0837391d`. The new [hosted run](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/48922361531) passed Backend, Frontend, Container and CI Gate.

| Procedure | Observed result |
| --- | --- |
| Windows, Java 25, Maven wrapper, disposable PostgreSQL 18.6, MockMvc and fake mail. Run `-Dtest=PrivacyResponseIntegrationTest test` and `clean verify`. | 4/4 focused cases and 291/291 full suite passed, zero failures, errors or skips. |
| Real registration, code verification and login; dashboard activity; office draft and publish; applications from current student sessions | Each publisher type exercised both decisions. Only the selected study area appeared. Receipt keys excluded both email addresses before acceptance and after decline. Accepted receipt values matched the consenting actors. Withdrawal removed publisher access. |
| Feed, keyword results, listing detail, saved activity and restricted applicant APIs | Public projection allowlists rejected unexpected keys and nested objects. Synthetic private markers were absent. Seeded saved count was one. For an active application, anonymous detail returned 401, colleague and other-organization reads and requests returned 404, suspension and role revocation denied detail with 403 and hid both addresses from the student's receipt. |
| Node 24.16.0, npm lockfile, typecheck, lint, Vitest, Playwright, API generation and production build | 216/216 unit tests and 20/20 mock-backed Chromium scenarios passed. Typecheck, lint and build succeeded. Generated API types matched Git. Standard formatting flagged CRLF on Windows. The same file set passed Prettier with automatic line endings. |
| Live local Spring OpenAPI compared with frontend/openapi/openapi.json | All 40 path contracts and all components matched. #151 adds three institutional applicant routes. #152 changes no endpoint schema. |

**Real-browser rehearsal.** A separate loopback Chromium run used the production frontend served by Spring, disposable PostgreSQL and private Mailpit. The driver adapted the existing company application rehearsal to the institutional area. Four synthetic UPRM accounts registered through the UI, retrieved their emailed codes, verified and signed in. Two received separate institutional memberships as database fixtures. Both students opened the actual student dashboard. The office created and published an internship. Each student selected only study area, applied and revisited the receipt. The original poster read each response and requested contact. One student accepted and the other declined. Both decisions persisted after reload, the accepted pair saw their agreed addresses, the declined pair did not, and the other office received 404 on both records. The browser driver exited 0. The first Vite-proxy attempt received 403 at registration; a same-origin attempt with an 8-second navigation timeout also ended early. The completed run waited for session bootstrap and used a 30-second navigation timeout. These results are local.

Codex submitted the [#151 review](https://github.com/1uismar33r0/Colegio_Connect/pull/151#pullrequestreview-6310070716) and [#152 review](https://github.com/1uismar33r0/Colegio_Connect/pull/152#pullrequestreview-6310070891) as explicitly automated COMMENT reviews against the exact heads.

**Code review.** The transactional application service locks the listing and checks the original publisher's active account and organization-scoped role. Companies must retain approval. The projection uses selected fields and checks current eligibility of both parties before releasing the accepted addresses. Reads of a specific receipt and requests are scoped to the listing. The UI chooses the matching publisher area and excludes student-team listings from Apply. Two details need teammate disposition: both URL prefixes dispatch by the listing's actual source, so the route prefix itself does not enforce the publisher type specified in the policy matrix. The office overview also shows office-wide counts of unseen responses, including per-listing counts; the respondent rows themselves are poster-only. A human reviewer should confirm which aggregate scope is intended.

Verification locks the user row and writes the initial global STUDENT role in the verification transaction. V19 backfills every verified UPRM member, including office staff and suspended members. Application authorization still requires an active account. Existing roles survive conflict handling, and login does not repeat the grant. #129's later audited moderator overrides remain work for the role service. GitHub's closing references for #151 now contain only #31. #33 stays open for I7.

**Coverage limits.** Only the saved count exists at these revisions. Save/unsave/revisit record scanning depends on #23/#65. Finish the remaining listing/user endpoint inventory and human review before accepting #35 or #33. Organization application introductions exercise a different workflow from the team consent and pair-programming criteria in #52/#80. Integration requires a human teammate's review before #151 and a refreshed base/diff and CI check for #152 afterward.

<a id="rc-dec13-sync"></a>

#### December 13, 2026 - RC after #153

Live GitHub and fetched main `c4295fd2d715de7275e73a0a8bfa4f0e1fa0060a` included the original four privacy cases. Candidate `7d23ff7` contains that main and #156 `fff83d5`, #157 `b9b3d62`, #158 `5bbedd7`, #159 `1203b84` and draft #160 `d4079e1` on #158. Each passed a Git ancestry check. The complete tracked tree matched `0751b44`, including V19 through V22, security fixes and expanded tests.

On Windows with Temurin 25.0.5.1, Maven 3.10.2 offline and Docker Testcontainers, run the following in backend. The run on `a065e06` (same tree) passed 43 tests with zero failures, errors or skips. Registration passed 13, interest 8, response privacy 10, saved listings 7, sponsorship privacy 2 and Flyway upgrade 3.

```powershell
.\mvnw.cmd -o -B '-Dtest=RegistrationIntegrationTest,InterestIntegrationTest,PrivacyResponseIntegrationTest,SavedListingIntegrationTest,SponsorshipPrivacyTest,FlywayUpgradeIntegrationTest' test
```

Only the RC includes expanded coverage among these heads. Integrate it after #157. Human reviews and final CI remain release gates. Container builds for #156, #157 and #159 encountered HTTP 429 downloading Maven and were retried. No new benchmark or deployment. [Pairing coordination](https://github.com/1uismar33r0/Colegio_Connect/issues/52#issuecomment-7685632860) remains open for #52/#80.

#### December 13, 2026 - #35/#71 integration rehearsal

Local `integration/dec13-suite` at `8f415944727c3953abee7af778046181864711da` combines draft #153 (`eb12bb4`) with #157 (`86b7069`), including main `aa03bf1`. Windows, Java 25, PostgreSQL 18.6 Testcontainers and fake mail. From `backend`, Maven wrapper `-Dtest=PrivacyResponseIntegrationTest test` passed 9/9 and `clean verify` passed 305/305 with zero skips. No forbidden markers were observed in the tested cases. Hosted CI and human review of the combined change remain pending.

**Response inventory.** The [contract](../../frontend/openapi/openapi.json) has 42 paths and 50 operations. Of 26 GETs, CSRF has no response body. The other 25 are grouped below under `/api`. The [suite](../../backend/src/test/java/com/colegioconnect/listings/PrivacyResponseIntegrationTest.java) also checks login, writes and failure paths. Other mutations return identifiers, status, empty bodies or administrative projections covered by the role and moderation suites.

| GET routes | Checks |
| --- | --- |
| `listings/feed`, `listings/{id}/details`, `me/activity` | Public keys, search, tags, private markers and activity counts |
| `me/saved-listings` and `/{listingId}` beneath it | Exact envelope and state, nested feed allowlist, real PUT/DELETE, CSRF, anonymous and nonstudent denial, spoofed user ID, cross-user isolation, metadata only for hidden, closed and removed listings |
| `auth/me`, `student/application-profile`, `student/applications` | Caller identity, private profile isolation, selected fields and consent |
| Both `company` and `institution` listing collections, their `/{listing}/applicants` collections and `/{id}` details, `company/dashboard`, `institution/overview` | Publisher scope, unrelated student markers, receipt allowlists and ownership denials. #154 resolved the earlier route and aggregate findings. |
| Under `admin`, `users`, `role-assignments`, `accounts/{id}/restrictions`, `companies`, `companies/{id}/listings`, `listings/{id}/moderation`, `review-queue`, `organizations/pending`, `audit-events` | Anonymous and student denials, moderator reads screened for unrelated private values. Audit actor and target IDs are legitimate. These are marker checks, not exhaustive field allowlists. |

**Browser evidence.** On the same application tree, Node 24 and Chromium passed 228 unit tests and 23 mock-backed browser scenarios. A separate production-build probe counted one feed request and 20 saved-state requests for 20 mocked cards. Latency was not measured. With local Spring, PostgreSQL and Mailpit, synthetic UPRM registration, verification, login, dashboard access, office publication, student save/revisit/remove, both contact decisions and foreign-office denial passed. Office permissions were seeded. These application decisions do not cover #52/#80.

<a id="te-30"></a>

### TE-30 - Saved listings: save, unsave and revisit (#23/#65, I4)

**Revision and scope.** December 13, 2026, branch `feat/issue-23-saved-listings`, based on main `e9a2ed0`, uncommitted working tree at the time of the run. The `saved_listings` table already existed from V7, so there is no new migration. New endpoints, all behind `@authz.canStudent`:

- `GET /api/me/saved-listings` (paged, newest first);
- `GET /api/me/saved-listings/{listingId}` (`{saved}`);
- `PUT /api/me/saved-listings/{listingId}` (idempotent save);
- `DELETE /api/me/saved-listings/{listingId}` (idempotent unsave).

Saving reuses `DiscoveryFeedService.DISCOVERABLE` in the same `INSERT … SELECT`, so only a listing the feed shows can be saved. Anything else returns the detail endpoint's 404. A saved listing that later leaves discovery is listed with `available=false` and no `listing` field. In the frontend, every feed card shows **Save** / **Remove from saved** for students only, the **Saved opportunities** page replaces the #23 placeholder, and the activity count refreshes after a change.

**Environment.** Windows 11 with no host JDK. Backend runs used `eclipse-temurin:25-jdk` (Temurin 25.0.5.1) with the Maven Wrapper (CRLF stripped in a container copy), and Testcontainers PostgreSQL 18.6 through the Docker Desktop 29.9.2 socket. The frontend used Node 24.16.0 after `npm ci`, and Playwright Chromium. All data was synthetic.

**Results.**

- **Focused backend run.** `SavedListingIntegrationTest`, `DashboardOpenApiIntegrationTest`, `DiscoveryFeedIntegrationTest` and `StudentActivityIntegrationTest` passed **39/39**. The seven new cases:
  - `TC-23-AC1`: save, state, list, revisit through `/details`, and unsave in all six categories, across all three trust labels, ending with zero rows;
  - idempotent save and unsave;
  - hidden, in-review, draft, closed, rejected, expired, pending-company and unknown listings: 404 with no title in the body, and no row written;
  - hidden, closed and lost-eligibility saves: listed without content, removable, and not re-savable;
  - newest-first order and page bounds;
  - one student can't read or delete another's saves (`userId` parameters are ignored);
  - denial cases: anonymous 401; office, company and role-less users 403; missing CSRF 403; revoked and suspended students 403.
- **Mutation checks.** In a throwaway container copy, removing `@PreAuthorize` failed the denial test (200 instead of 403). Replacing the eligibility clause failed two tests (204 instead of 404). The working tree was not changed.
- **Full backend suite.** `./mvnw --batch-mode verify` passed **295/295**, with no failures, errors or skips, and `BUILD SUCCESS`. That is main's 288 tests plus the 7 new ones.
- **OpenAPI.** The document generated from this branch's test context differs from the one generated from main `e9a2ed0` only by the two saved-listing paths (operation IDs `listSavedListings`, `getSavedState`, `saveListing`, `unsaveListing`) and the `SavedListing` and `SavedState` schemas. `FeedItem` also moves position, with no content change. Main's generated document matched the committed `openapi.json`, apart from the server URL, which was kept at `http://localhost:8080`. `schema.d.ts` was regenerated with `npm run api:gen`.
- **Frontend.** Lint, `prettier --check`, typecheck and build passed. `vitest run` passed **228 tests in 25 files**. The new cases cover:
  - Discover: save and remove with announcements and a refreshed count, existing saved state, the 404 message, and Save shown to students only;
  - Saved page: ordering with an unavailable row, revisiting details without a per-card state call, removal with focus moving to the list heading, removing an unavailable row, a failed removal, the empty state, URL paging, a load error, and axe.
- **Playwright.** **23/23 passed.** The two new axe page states (a Saved page with an unavailable row, and an empty Saved page) had no Critical or Serious violations. The new keyboard flow saves from Discover, opens Saved from the sidebar, opens details and removes the listing, by keyboard only. Its first run caught a real defect: disabling the button while a request was in flight dropped keyboard focus to the page body. The button now uses `aria-disabled` while busy, and the flow passes.

**Limits.** A Pass applies to this procedure only, and it does not accept I4. Teammate review and a CI run on the pull request are pending. No hosted or production-data run took place. On the feed page, each card makes one small saved-state request, up to 20 per page. This is not covered by the I3 discovery latency measurement in #25.

<a id="te-32"></a>

### TE-32 - Student role on UPRM email verification (#7/#36, US1)

**Revision and scope.** December 11, 2026, branch `fix/student-role-on-verify`, stacked on `feat/issue-33-office-responses` (TE-29). A browser check found that a newly verified `@upr.edu` account had no role: `RegistrationService.verify()` marked the email verified but never assigned `STUDENT`, while the role service refuses to assign `STUDENT` because "student roles are managed at registration". The team chose to give every verified UPRM account the Student role. `verify()` now inserts the global `STUDENT` assignment for `UPRM_MEMBER` accounts in the same transaction (`ON CONFLICT DO NOTHING`); company accounts get no role. V19 gives the role to UPRM accounts that were verified before the change. Office staff also register with `@upr.edu`, so they also hold `STUDENT`; their office role still comes from a moderator.

**Results.** Backend, macOS, Java 25, Docker Desktop and PostgreSQL 18.6 Testcontainers: `./mvnw clean verify` passed **287 tests** (BUILD SUCCESS). `correctCodeVerifiesEmail` now checks the Student role. The new `verifiedCompanyAccountDoesNotGetTheStudentRole` checks that a verified company account has no role. `FlywayUpgradeIntegrationTest` expects V19 and checks that the backfill gives the role only to verified UPRM accounts (not unverified UPRM or company accounts) and does not restore a revoked moderator role. A first run failed in test cleanup: verifying a company creates `company_application_owners` and registration rows that reference the organization, so `cleanDatabase` now deletes those first. No API change, so OpenAPI was not regenerated.

**Limits.** No hosted CI result yet; teammate review pending. Existing sessions keep their old roles until the user signs in again.

**December 11, 2026, #33/#70 correction.** On Windows with Java 25 and PostgreSQL Testcontainers, the implementation at `459164f84bc59c9778886b2e370a0c73c49a6570` passed 13/13 focused tests (`OfficeApplicationsIntegrationTest,OfficeOverviewIntegrationTest,ApplicationPrivacyIntegrationTest`) and 288/288 tests under Maven clean verify. Both opposite route families denied list, detail and contact actions. Office colleagues retained published/draft totals and listing metadata while their response total was zero and other posters' per-listing counts were null. [PR #154](https://github.com/1uismar33r0/Colegio_Connect/pull/154) targets the exact #151 branch for teammate security review. No new API fields or types.

<a id="te-29"></a>

### TE-29 - Applications on all organization listings and office respondents (#31/#69, #33/#70)

**Revision and scope.** December 11, 2026, branch `feat/issue-33-office-responses`, based on main `ee34ea5`. Before this change, applications worked only on company internships (TE-24). Now `ApplicationService` accepts applications on any discoverable organization listing (company or office/department, every category), including company capstone calls (I10). `lockPublisher` picks the publisher check from the listing's source label (`CompanyPublishing.lock` or `OfficePublishing.lock`), so reads, contact requests and student decisions always require the original poster with a current role. Contact visibility now accepts a current `INSTITUTIONAL` office poster as well as a current `COMPANY` poster. New endpoints: `/api/institution/listings/{id}/applicants`, `/{applicantId}` and `/{applicantId}/request-contact`. Frontend: Apply appears on every organization listing (not on student team projects), the office **My opportunities** page has **Applicants**, the company page shows **Applicants** for every published listing, and the apply and decision texts no longer say "internship" or "business email".

**Results.**

- Backend, macOS, Java 25, Docker Desktop and PostgreSQL 18.6 Testcontainers: `./mvnw clean verify` passed **286 tests**, zero failures, errors and skips. The four new `OfficeApplicationsIntegrationTest` cases cover: an office listing takes an application and its poster sees only the chosen field; a same-office colleague and another organization get 404 for reads and contact requests; contact is shared only after acceptance and disappears for both sides when the office role is removed; a student can respond to a company capstone call but not to a student team project; and the office endpoint serves the original poster and returns 404 to a colleague.
- OpenAPI: `npm run api:fetch` against the local Compose backend saved **40 paths**. Compared with main, it adds only the three office applicant paths (`officeApplicants`, `officeApplicant`, `officeRequestContact`). No schema, existing path or operation ID changed. The example server URL is back to the documented `http://localhost:8080` default.
- Frontend, Linux, Node 22.23.5 (CI uses Node 24), clean `npm ci` copy: `api:gen` comparison, typecheck, lint, `prettier --check .` and build passed. `vitest run` passed **216 tests in 24 files**, including three Apply cases (office listing, company listing, student project without Apply) and the office Applicants test.

**Limits.** No browser run or hosted CI result is recorded here yet. The proposal requires another member to review authorization and contact-release code; that review is pending. The office overview still counts responses for the whole office, while the company dashboard counts only the poster's own listings; the counts carry no student data. AC2 of #33 (issue-wide I7 scan) is part of #35.

<a id="te-28"></a>

### TE-28 - Office and department publishing (#18/#59, #20/#62)

**Revision and scope.** December 11, 2026, branch `feat/issue-18-office-publishing`, based on main `fd8f524`. TE-23 covers company authoring. This change adds the same draft flow for UPRM offices and departments: `OfficePublishing`, `/api/institution/listings`, V18 (optional `external_form_url`), and the **My opportunities** page in the office area. Offices can use all six categories. Listings get the `VERIFIED_UPRM_INSTITUTION` label on the server. Writes require the original poster, an active verified UPRM account and the current `INSTITUTIONAL` role in that office or department (`DashboardAccess.requireOffice`). Submission calls the existing lifecycle, so an unflagged office publishes directly (Table 9). A research-participation listing can store an optional `https://` external form link (#18 task). Database and service checks reject it for other categories and for non-https values.

**Results.**

- Backend, macOS, Java 25, Docker Desktop and PostgreSQL 18.6 Testcontainers: `./mvnw clean verify` passed **254 tests**, zero failures, errors and skips. The four new `OfficePublishingIntegrationTest` cases cover all six categories (create, edit, stale version, submit, feed visibility), the external form link rules, a same-office colleague (404), a company member (403), role loss on an existing draft (403), and endpoint validation (blank detail, past deadline, unknown category). `FlywayUpgradeIntegrationTest` now expects V18. An earlier run failed because the test JSON omitted `version`; Jackson 3 rejects a missing primitive, so the request got 400 before authorization. The test now sends `version`.
- OpenAPI: `npm run api:fetch` against the local Compose backend saved **35 paths**. Compared with main, it adds only the three `/api/institution/listings` paths and the `OfficeDraft` and `OfficeEntry` schemas. No existing path, schema or operation ID changed. (Earlier attempts reused the company record names `Draft`/`Entry` and method names, which overwrote the company schemas and renamed company operation IDs; the office records and controller methods were renamed.)
- Frontend, Linux, Node 22.23.5 (CI uses Node 24), clean `npm ci` copy: typecheck, lint, `prettier --check .`, build and `api:gen` comparison passed. `vitest run` passed **190 tests in 21 files**, including two new page tests (six categories, form link field only for research participation, draft save request) and the updated office overview link test. The new test first exposed that the "Draft saved." message disappeared while the list reloaded; the message now lives above the reloading list.

**Integration verification, December 11.** Codex tested the combined office and discovery changes against main `b1231ac` in local Chrome with Java 25 and disposable PostgreSQL 18.6. The owner used **Institution → Create opportunity → Post an opportunity** to save and submit two research-participation listings. Both displayed Published. A colleague in the same office saw no drafts to edit. The ownership test also returned 404 for that colleague’s edit and submit attempts. A transaction test confirmed a pending draft write holds the institutional grant until commit.

A student searched by keyword and category and opened both listings. The linked listing displayed **Open research participation form** with the exact saved HTTPS destination. The second listing omitted the link. A moderator saw the same details and Back restored the filtered URL. After the student reported the first listing and a moderator hid it, the refreshed student feed omitted it and the detail request returned 404 without its URL. The external destination was not visited. [Student detail in Chrome](office-research-detail.png)

The 34 focused backend checks and 212 frontend unit tests passed. Lint, typecheck and build passed. OpenAPI and frontend types were regenerated from the running backend. [Final revision, CI and merge record](https://github.com/1uismar33r0/Colegio_Connect/pull/150)

**Follow-up.** Luis’s wording review for the two research category fields remains under #20. Office applicant responses remain under #33. The browser observations above are local.

<a id="te-24"></a>

### TE-24 - Ordinary internship applications and introductions (#31/#69 and #33/#70)

**Local revision.** December 9, 2026. Code and browser runner: `b366d6a23f0f9fea4753c9fbd6c350d04ec91e85` on `gabriel/company-applications`, based on publishing head `985f6a9`. Fetched origin and inspected canonical #31, #33, #50 and #52, proposal US8/US9, fetched teammate refs and PRs. The local base already contained the V7 uniquely keyed response table, company dashboard, current authorization, shared discovery predicate, moderation, and after-commit notification adapter. No separate respondent writer or editable student profile implementation was found. [Prototype policy and review boundary](../listings/applications.md).

**Verification.** Java 25, disposable PostgreSQL 18.6, local Mailpit and Chrome. Only synthetic accounts. The new database, mail and application used separate loopback ports from the publishing demo.

- From `backend`, `.\mvnw.cmd -B -ntp "-Dtest=ApplicationPrivacyIntegrationTest" test` passed 4 PostgreSQL tests. They cover simultaneous submission retries, immutable snapshots, changed-preview denial, deadline boundary, verified student requirement, different students, a same-company colleague, role revocation, withdrawal, final decline, and privacy-safe notification bodies.
- `.\mvnw.cmd -B -ntp clean verify` passed **231 tests**, zero failures/errors/skips. An earlier run exposed an unrelated timestamp assertion: PostgreSQL returned microseconds and the host bound had another 400 nanoseconds. The regression assertion now compares at database precision.
- From `frontend`, ran `npm.cmd ci --offline --no-audit --no-fund`, `npm.cmd run api:fetch` against port 18131, retained the repository's documented default server URL, and ran `npm.cmd run api:gen`. OpenAPI 3.1.0 contains 31 paths. Lint, typecheck and production build passed. `npm.cmd test` passed **186 tests in 20 files**.
- From the root, `node scripts/testing/company-applications-chrome.mjs` uses `CHROME_PATH`, `PLAYWRIGHT_CORE`, and `APPLICATION_ACCOUNTS` (local account directory below). The runner opens independent publisher, student, second student, moderator and foreign-company contexts. It creates a fresh internship via the publisher form and handles the existing moderation/trust route. Final case: **Estuary mapping internship c1eacb4e**, listing `01a25cc6-879f-7773-8052-5dcf4e64d81a`.
- Two applicants set SCIENCE and GRADUATE on their private profiles, previewed and shared only SCIENCE. Each receipt survived refresh; retry returned the original ID. PostgreSQL snapshots contained only `{"studyArea":"SCIENCE"}`. Both parties saw the contact offer before deciding, without the counterpart address. One accepted; the other declined. The company detail API and both dashboards were checked for the agreed addresses or their absence. Opening the accepted applicant's review URL as a second approved company showed an access error and no receipt; collection, individual GET and request-contact POST all returned 404. The negative checks also ran on the declined case. Local SMTP application notices had one recipient and a generic sign-in message.
- Human authorization and contact-release review remains unassigned per the requester. No human pairing, security approval or hosted CI result is recorded. Evidence covers the ordinary company internship prototype, not #50/#52 or issue-wide privacy acceptance.

**Repeat on the local demo.** Open `http://127.0.0.1:15131/login` in independent browser profiles. Use the two-line synthetic logins in `%LOCALAPPDATA%/ColegioConnect/applications-demo` (company, student, second-student, moderator and other-company text files). Credentials are outside Git.

1. Company: **Company > + Post an opportunity**, choose Internship, enter a unique title, description, learning objectives and future deadline. **Save draft > Submit listing**. If IN_REVIEW, moderator: **Moderation > Review [title] > Approve listing > Confirm decision**.
2. Student: **Student > Profile**, choose study area and study level, **Save profile**. **Browse listings > View details > Apply** on the new title. Select one field, inspect the preview, then **Submit application > View receipt**.
3. Company: refresh **Company**, find the exact title under **My opportunities**, choose **Applicants > Review application [receipt]**, check the shared snapshot and offered address, then **Request contact**.
4. Student: refresh **My responses**, read the disclosure and choose **Accept contact**. Refresh the company review. Repeat with the second student and choose **Decline contact**. To test isolation manually, paste the company review URL into the other-company profile. Port 15120 remains the independent prior publishing demo.

<a id="te-23"></a>

### TE-23 ? Company publishing and student discovery (#18/#59, #20/#62)

**Revision and scope.** Local code `dbb802d66f90d0f9b99c5e2655bcd5eb59dc5ecc` on `gabriel/company-publishing`, based on verified #16 head `b81a8b7`. Fetched origin and checked the canonical issues and PRs on December 9, 2026. Luis's role pages (`7b04c07`) and wireframes (`182d6d6`) provide the dashboard design. The base incorporates Cristian's identity and authorization work, #127's read model, and the lifecycle, trust and moderator queue from #140/#141. No separate company authoring implementation was located in the fetched refs. No PR was published for this rehearsal.

**Form and permissions.** The approved proposal's company-role table permits jobs, internships, COOPs and capstone calls. Figure 2 supplies the common listing fields. The form requires a title, description, future Puerto Rico deadline, and category-specific text. The proposed field labels are job responsibilities, internship learning objectives, COOP work term and capstone project scope. The proposal does not prescribe these exact field names; Cristian and Luis should confirm them before acceptance. PostgreSQL retains the category and its detail together. Previously stored records can have no detail. Legacy drafts must be completed before submission. Both research categories remain unavailable to companies. Faculty/office authoring and the research-participation external-form path remain open under #18/#20.

Writes resolve the signed-in user and approved organization on the server. Draft creation fixes the original poster, company label and DRAFT status. Editing requires the original poster, active verified account, current scoped membership, approval, draft state and matching edit version. Submissions and state changes call the existing lifecycle service. Company approval alone confers no listing approval. Three distinct moderation-approved publications unlock the existing direct-publication path, subject to the current flag and trust policy.

**Local demo.** Open `http://127.0.0.1:15120/login` in separate browser profiles. On the rehearsal host, the access-controlled directory `%LOCALAPPDATA%/ColegioConnect/publishing-demo` holds two-line synthetic logins in `company.txt`, `student.txt`, `moderator.txt` and `other-company.txt`. For a fresh trust history, register a new company at `/register`, verify through local Mailpit on port 18225, and approve its organization in the moderator queue.

1. Company: open **Company ? + Post an opportunity**. Choose **Internship**, enter a distinctive title, description, learning objectives and a future application deadline. Click **Save draft**. Reload, select **Edit draft**, change the objectives and save. Click **Submit listing** and check **IN_REVIEW** in **My opportunities**.
2. Student: open **Browse listings**. The pending internship must be absent. Moderator: open **Moderation ? Review [title] ? Approve listing ? Confirm decision**.
3. Student: refresh Discovery and click **View details** on that exact card. Check the edited learning objectives and deadline. Refresh the company dashboard for **PUBLISHED**. The automated browser check also uses a second approved company's session and current CSRF token to attempt a direct edit.

**Results, December 9, 2026.** A clean archive of the code revision above passed `backend/.\mvnw.cmd --batch-mode --no-transfer-progress clean verify` with Java 25 and PostgreSQL 18.6 Testcontainers: **227 tests, zero failures/errors/skips**. Company-specific checks cover all four permitted categories, malformed/unsupported input, stale edit versions, approval loss and review visibility. From `frontend`, ran `npm.cmd ci --offline --no-fund --no-audit`, `npm.cmd run api:fetch` against port 18120, normalized the snapshot server to the project's localhost:8080 default, and ran `npm.cmd run api:gen`. OpenAPI 3.1.0 has 23 paths. Lint, TypeScript and the production build passed (`npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd run build`). `npm.cmd test`: **186 tests in 20 files passed**.

`node scripts/testing/company-publishing-chrome.mjs` used installed Chrome with `CHROME_PATH`, `PLAYWRIGHT_CORE` and `PUBLISHING_ACCOUNTS` pointing to the local synthetic login directory. It registered and verified a fresh applicant, approved the company through the moderator UI, and exercised separate publisher, student, moderator and foreign-company sessions against a new local PostgreSQL database. The final internship was **Coastal sensors internship 0ce62e7b**, `01a25cb3-a2e0-76e3-863a-9b07a11d771d`. Draft content survived reload and edit. A valid foreign-company PUT returned 404. The pending listing was absent from the feed and its detail URL returned 404. After moderator approval, its exact ID appeared in Discovery and its updated objectives rendered on **View details**. Closing removed it and renewal restored it. Both the previous #16 demo and the publishing instance remained available. Peer review of authorization and category requirements, hosted CI, and non-company publishing remain outstanding.

<a id="te-22"></a>

### TE-22 ? Company registration and approval (#16/#55)

**Local code under test.** On December 9, 2026, `6b1a1024e4fcd2b945352a435b553fcada4da39d` on `gabriel/issue-16-company-registration`. Fetched origin before selecting PR #141 head `dab2ced`. Its ancestry includes #140's listing submit policy, Luis's role pages, Cristian's registration and authorization work, and merged [PR #119](https://github.com/1uismar33r0/Colegio_Connect/pull/119) at `2267d52`. The change adds an application action to the shared queue and uses the existing moderator-only decision endpoint.

**Workflow.** UPRM registration retains its institutional domain check. Company applicants give their organization name, description and business address. The existing emailed code verifies control of that mailbox. A verified application appears in the moderator queue and links its owner to a read-only dashboard. The existing locked decision transaction records the organization status and audit event. Approval grants the scoped COMPANY role to the verified external owner. Rejection requires a reason. Both decisions appear on the owner dashboard and trigger email after commit. Local mailbox verification exercises SMTP delivery to Mailpit. Production delivery and automatic retries were outside this run.

**Procedure and results.** Windows, Java 25, Docker PostgreSQL 18.6, Mailpit v1.31.5 and Chrome 158. The new registration test first failed on the existing institutional-only handler. It passed on the final code.

- From `backend`, `.\mvnw.cmd -B -ntp clean verify` passed 224 tests, zero failures, errors or skips. Coverage includes pending and rejected company submission denial through the listing service, same-session authorization checks, the moderation trust threshold, transaction rollback and database upgrades.
- From `frontend`, `npm.cmd ci --offline --no-audit --no-fund`, `npm.cmd run api:fetch` against the local JAR, and `npm.cmd run api:gen`. OpenAPI 3.1.0 contains 19 paths. The snapshot retains the project's default localhost server URL. `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd run build` and `npm.cmd test` passed, with 186 tests in 20 files.
- From the worktree root, `node scripts/testing/company-registration-chrome.mjs`. The runner uses `CHROME_PATH`, `PLAYWRIGHT_CORE` and `MODERATOR_FILE` (local two-line synthetic login). Register two fresh companies via the website, repeat each submission, check the queue before verification, verify with the local mailbox, sign in, inspect pending status, and decide each application in an independent moderator context. Verify approval and rejection, dashboard reason, decision email, audit screen and disabled publisher button. The duplicate check is per normalized account email. Organization display names are not unique identifiers.
- On this demo host the site is `http://127.0.0.1:15116` and Mailpit is `http://127.0.0.1:18125`. Use synthetic addresses only. A fresh browser profile can register from `/register`; another can sign in at `/login` and open `/moderation`. Return to `/company` in the first profile and refresh.

**Acceptance and review.** AC2 covers the organization decision audit. AC1's negative checks pass at the server. AC1's approved-company website journey ends on **Organization dashboard ? + Post an opportunity** (disabled). #18 owns category validation and listing creation and #20 owns the publisher screens. Company approval grants eligibility to submit; #17/#19 separately decide listing review and publication. Cristian's independent authorization review should cover the verified-owner link, grant scope, rejected-owner read access, and continued publishing denial. Luis should review the moderator and applicant journeys. Human review and hosted CI remain open before integration.

<a id="te-21"></a>

### TE-21 — Moderator decisions in Chrome with zero offices (#37/#72 and #39/#73)

December 8, 2026. Local implementation `274fcc743616d7475caa221bd14b195ab51c03ff` on `gabriel/issue-39-moderation` starts at verified #37 head `7b5e310`. Live #39 was open with no comments or assignee. PR #140 was open at `c5250f4` with no submitted reviews. Fetched main was `0397d98`. The [moderation contract](../listings/moderation.md) records the defined restrictions and outstanding LIMITED decision.

| Directory | Procedure on Windows | Result on tested code |
| --- | --- | --- |
| backend | `.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ModerationCaseIntegrationTest,ReviewQueueIntegrationTest,ListingReportIntegrationTest,ListingLifecycle*Test,Audit*IntegrationTest,FlywayUpgradeIntegrationTest,DiscoveryFeedIntegrationTest' package` | 130/130 passed. Covers stale decisions, authorization, CSRF, duplicate suspension, forced audit rollback, V13 upgrade, report concurrency, expired clearance and company/poster trust. |
| backend | `.\mvnw.cmd --batch-mode --no-transfer-progress clean verify` | 223/223 passed with Java 25.0.5.1+2 and PostgreSQL 18.6 Testcontainers. Zero errors, failures or skips. |
| frontend | `npm.cmd test -- src/pages/moderation/ReviewQueue.test.tsx src/pages/moderation/RoleManagement.test.tsx src/pages/moderation/AuditLog.test.tsx src/pages/student/StudentDiscover.test.tsx` | 52/52 passed across four files. The case UI asks for fresh confirmation after a 409 and displays the returned CLOSED state. |
| frontend | `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd test`, `npm.cmd run build`, `npm.cmd run format:check -- --end-of-line auto` | Passed on Node 24.16.0/npm 11.13.0. Full suite 186/186 across 20 files. Strict `prettier --check .` also passed on the frontend bytes committed to Git. |
| frontend | `npm.cmd run api:fetch` from the verified JAR, then `npm.cmd run api:gen` | OpenAPI 3.1.0 contains 19 paths. Preserved the localhost:8080 example after fetching on an ephemeral port. Repeated generation and `git diff --exit-code -- src/api/schema.d.ts` passed. |
| repository root | `.\scripts\testing\moderation-chrome.ps1` | Headless Google Chrome 158.0.8127.108, real backend and PostgreSQL 18.6, zero organizations before and after the run. Ten expected audit records matched ten actual events. |

**Reproduction.** Build the JAR with the Maven command above and install the frontend dependencies (`npm.cmd ci` from `frontend`). Set JAVA_HOME to Java 25, CHROME_PATH to the Chrome executable, and PLAYWRIGHT_CORE to an installed Playwright Core module (1.64.1 in this run). The [launcher](../../scripts/testing/moderation-chrome.ps1) creates a disposable database and loopback servers. The [browser test](../../scripts/testing/moderation-chrome.mjs) seeds five synthetic accounts, one student team and three listings. It moves one hidden listing’s deadline into the past to exercise expiry. Reports, listing decisions and account changes go through the UI.

**Observed outcomes.** Approve returned PUBLISHED for one listing and reject returned REJECTED for another. Two reports left a published listing visible and the third hid it. Clearing the first hold returned PUBLISHED, restored discovery and resolved exactly three reports. The original poster’s separate report stayed open. Clearing the expired hold returned CLOSED and kept it out of discovery. The moderator then manually hid and removed the first listing. Removal resolved its remaining report and flagged the poster. The moderator cleared that flag and separately suspended the account. An established session received HTTP 403 and a new login returned ACCOUNT_SUSPENDED.

Both automatic holds had one SYSTEM event each, with the correct triggering report, count, threshold, policy version and time. All eight human decisions had the expected moderator UUID, target, action and time. Audit counts describe the exercised workflow. Team review, hosted CI and project-wide I8 acceptance are pending.

On the starting revision, the new backend tests found the missing pending queue item and missing moderator endpoints. The frontend test found the listing Review button disabled. The first Chrome run exposed an ambiguous test locator when two listing dialogs were mounted. Scoping it to the open dialog fixed the driver; the final run used a fresh database.

<a id="te-20"></a>

### TE-20 — Third report, automatic hide and moderator clearance (#37/#72)

December 8, 2026. Tested implementation `442cf6abfac228ff133e0590dde1e3519e85e6d5` on local `gabriel/issue-37-report-intake` follows the intake baseline `f110c3f`. The [v1 rule for teammate review](../listings/reporting.md#auto-hide-proposal) defines qualifying reports, clearance and audit attribution. The [earlier browser run](#te-19) covers the intake dialog and queue on its recorded revision.

| Directory | Command | Result |
| --- | --- | --- |
| backend | `.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ListingReportIntegrationTest,ListingLifecycle*Test,AuditControllerIntegrationTest,ReviewQueueIntegrationTest,DiscoveryFeedIntegrationTest,DashboardOpenApiIntegrationTest,FlywayUpgradeIntegrationTest' package` | 124/124 passed. Includes the #17 trust and #19 expired-clearance regressions, lock contention and the V12 upgrade. |
| backend | `.\mvnw.cmd --batch-mode --no-transfer-progress clean verify` | 219/219 passed, zero failures, errors or skips. Windows, Java 25.0.5.1+2, PostgreSQL 18.6 via Testcontainers. |
| frontend | `npm.cmd run api:fetch`, `npm.cmd run api:gen` | Exported OpenAPI 3.1.0 (17 paths) from the verified JAR against a disposable database. Normalized the temporary port to the existing localhost:8080 example. Regeneration matched the committed types. |
| frontend | `npm.cmd test -- src/pages/moderation/AuditLog.test.tsx src/pages/moderation/ReviewQueue.test.tsx src/pages/student/StudentDiscover.test.tsx` | 37/37 passed across three files, including the System attribution in the existing audit view. |
| frontend | `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd test`, `npm.cmd run build`, `npm.cmd run format:check -- --end-of-line auto` | All passed on Node 24.16.0 and npm 11.13.0. Full suite 185/185 across 20 files. |

Before implementation, three new backend cases failed on the intake baseline. The listing stayed published after the third report, both competing reporters succeeded, and the forced audit failure never triggered. The new audit-view test also failed to find the automatic action label.

With two qualifying reports the feed still returned the listing. The third hid it immediately. A retry retained the original report. Competing third and fourth submissions returned 204 and 404 with one automatic audit event. Manual hide waiting behind an automatic hide returned 409. The audit API exposed the listing, SYSTEM actor, triggering report, count, threshold, policy version and timestamp.

A database constraint forced the automatic audit insert to fail. The third report and status change rolled back, the listing stayed discoverable, and a retry succeeded. A forced clearance audit failure also rolled back report resolution. Successful clearance restored visibility on a current listing and resolved only the participating reports. Three fresh reporters could trigger a later hold. The trusted company still published directly during the hold. A separate confirmed removal reset its credit and flagged the poster.

Verification is local. The #39 moderator decision UI, teammate review and hosted CI remain pending.

<a id="te-19"></a>

### TE-19 — Report intake, retries and moderator delivery (#37/#72)

December 8, 2026. Local implementation `1c9d022d10f6d1aadbc18e62b041b8240b739f03` on `gabriel/issue-37-report-intake`. From the live [PR #140](https://github.com/1uismar33r0/Colegio_Connect/pull/140) head `c5250f472aed9a4c9d71ac638514407f9128efb9`, its four checks were successful and it remained open. Fetched main was `0397d98`. The [#37 contract](../listings/reporting.md) records the policy search and approval question.

| Directory | Procedure on Windows | Result |
| --- | --- | --- |
| backend | On the prior implementation, `.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ListingReportIntegrationTest' test` | All three report tests failed on the missing endpoint. |
| backend | `.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ListingReportIntegrationTest,ReviewQueueIntegrationTest,DiscoveryFeedIntegrationTest,ListingLifecycle*Test,DashboardOpenApiIntegrationTest' test` | 109/109 passed on Temurin 25.0.5.1+2 with PostgreSQL 18.6 Testcontainers. |
| backend | `.\mvnw.cmd --batch-mode --no-transfer-progress clean verify` | 215/215 passed, zero failures, errors or skips. |
| frontend | `npm.cmd test -- src/pages/student/StudentDiscover.test.tsx src/pages/moderation/ReviewQueue.test.tsx src/pages/roleAccess.test.tsx src/api/roleData.test.ts` | 58/58 passed. Initial dialog and general-user navigation tests failed before implementation. jsdom tests emulate native dialog opening and closing. Chrome results are below. |
| frontend | `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd test`, `npm.cmd run build`, `npm.cmd run format:check -- --end-of-line auto` | All passed with Node 24.16.0 and npm 11.13.0. Full suite 184/184 across 20 files. |
| frontend | `npm.cmd run api:fetch` against the packaged backend and a disposable PostgreSQL database, then `npm.cmd run api:gen` | OpenAPI 3.1.0, 17 paths. Normalized the ephemeral server address to the existing localhost:8080 snapshot example. Repeated generation and `git diff --exit-code -- src/api/schema.d.ts` passed against the implementation commit. |

Concurrent HTTP requests from the same verified user and another user produced two distinct report rows and one moderator queue item. Valid retries preserved the original reason, including after a listing was hidden and its report marked CLEARED. Coverage includes CSRF, anonymous, suspended and unverified accounts, invalid reasons, unknown listings, expiry, drafts and publisher-role loss. Tests assert that open reports leave listings discoverable and preserve reporter privacy in the queue.

**Browser verification.** Playwright Core 1.64.1 drove headless Chrome 158.0.8127.108 against Vite, the packaged backend and an isolated PostgreSQL 18.6 database with a student-team listing and zero offices. A verified account with no role followed **Browse listings**, opened the native modal, and pressed Escape. Focus returned to the report button. Submitting, refreshing and submitting a different reason produced two HTTP 204 responses. SQL verified exactly one OPEN row with the first reason. A separate moderator session saw the listing and its verified team label on both queue routes. The browser driver was installed under Temp. The backend, frontend and database were stopped after the run.

Automatic hiding, its cause-bearing audit event, post-hide discovery exclusion, and the full I9 moderation journey await the [team decision](../listings/reporting.md#auto-hide-proposal) and #39. This branch has local verification only.

<a id="te-18"></a>

### TE-18 — Approved company trust and combined lifecycle verification

December 8, 2026. Implementation `c8d2ce365b6f5e079df32ee11c7a765065b99d7c` follows `f7cf126` on `gabriel/issue-19-listing-lifecycle`, based on fetched main `0397d98`. The user conveyed team approval of the [three-listing company policy and #19 ownership scope](../listings/lifecycle.md). The live canonical issues #17 and #19 were open and unassigned. No competing open PR for the branch was found.

Local environment was Windows, Temurin 25.0.5.1+2, Docker Desktop 29.5.2 and PostgreSQL 18.6 Testcontainers. The red test on the prior implementation returned IN_REVIEW for the first submission after three qualifying publications. Final results follow.

| Directory | Command | Result |
| --- | --- | --- |
| backend | `.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ListingLifecycle*Test,DiscoveryFeedIntegrationTest,FlywayUpgradeIntegrationTest,DashboardOpenApiIntegrationTest,AuditControllerIntegrationTest' test` | 114/114 passed. Includes the #19 expiry, departed-poster clearance, owner denials, audit rollback, discovery and scheduler regressions. |
| backend | `.\mvnw.cmd --batch-mode --no-transfer-progress clean verify` | 212/212 passed, zero failures, errors or skips. Application JAR packaged. |
| frontend | `npm.cmd test -- src/pages/moderation/AuditLog.test.tsx` | 6/6 passed, including the readable clearance action and target. |
| frontend | `npm.cmd run typecheck`, `npm.cmd run lint`, `npm.cmd test`, `npm.cmd run build` | All passed. 180/180 tests across 20 files. |
| frontend | `npm.cmd run api:gen`, `git diff --exit-code -- src/api/schema.d.ts`, `npm.cmd run format:check -- --end-of-line auto` | Generated types matched the commit. Windows checkout formatting passed with native line endings. The backend test also checked the new audit action in the live OpenAPI response. |

Persisted tests cover the third moderated publication, submission by another member, duplicate attempts, resubmission, renewal, a report without removal, isolation between companies, reset, three fresh approvals, the cross-membership poster flag, unauthorized and repeated clearance, and clearance rollback. PostgreSQL lock-wait tests order a colleague’s submit against the third approval and a removal, then order approval after a removal. The migration test verifies distinct credits after a dated removal and conservative recovery for an undated legacy removal.

Coverage ends at the real submit and moderation services, the published API schemas and the existing rendered read views. #18/#20 own interactive creation and submission, #37 report intake, and #39 moderator controls including poster-flag clearance. Reassignment is a follow-up. Team code review and hosted checks are tracked on the combined PR.

<a id="te-17"></a>

### TE-17 — Source labels and trusted submission (#17, historical alias #57)

December 8, 2026. Fetched `origin/main` at `0397d98f6316d74033941866d985c0acd391c9e0`. Reviewed #19 parent `02fa89ee9dd9abf58af4955c965a774e5fa48f51`. Tested #17 code `a4c8278a40121b0dc3ae1045ef40c548e30ee76f` on `gabriel/issue-19-listing-lifecycle`. Live #17 and #19 were open, unassigned, and had no comments. Historical #57 and #61 returned HTTP 410. The branch/PR inspection found no overlapping trust implementation. [Cristian’s #127 review](https://github.com/1uismar33r0/Colegio_Connect/pull/127#issuecomment-6783519474) covers the earlier read model. See the [source policy](../listings/lifecycle.md#source-policy) for approved rules, branch decisions and the unresolved company threshold.

**Backend.** Windows PowerShell, Temurin 25.0.5.1+2, native Maven wrapper, Docker Desktop 29.5.2 and PostgreSQL 18.6 Testcontainers. JAVA_HOME selected Java 25, PATH used its bin directory, and the shell cleared DEBUG. Commands ran from `backend`.

| Command | Result |
| --- | --- |
| `.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ListingLifecycleTrustIntegrationTest,DashboardOpenApiIntegrationTest,OfficeOverviewIntegrationTest,CompanyDashboardIntegrationTest' test` | Before implementation, 5 of 12 failed on institutional submission, its deadline, missing source labels or OpenAPI shape. |
| `.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ListingLifecycleConcurrencyIntegrationTest#waitingSubmitRechecksAccountAfterSuspensionCommits' test` | The regression failed on the intermediate code when the enclosing transaction had already loaded the poster. The final runs include the corrected database check. |
| `.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ListingLifecycle*Test,DiscoveryFeedIntegrationTest,OfficeOverviewIntegrationTest,CompanyDashboardIntegrationTest,DashboardOpenApiIntegrationTest,ReviewQueueIntegrationTest,FlywayUpgradeIntegrationTest' test` | **111/111 passed**. |
| `.\mvnw.cmd --batch-mode --no-transfer-progress clean verify` | **208/208 passed**, zero failures, errors or skips. Includes authorization, migration upgrade, audit rollback, expired clearance and scheduler regressions. |

Synthetic persisted fixtures call the same submit and moderation services that future publisher and moderator callers will use. Tests observe status, discoverability, the real moderator removal and the flag's effect on another submission. PostgreSQL blocking checks force submit to wait for a confirmation or suspension. The V9→V10 test exercises historical removed, hidden and open-reported listings. The company test covers first submission and submission after an approved listing. No positive company graduation boundary exists to exercise.

**Frontend and OpenAPI.** Windows, Node 24.16.0 and npm 11.13.0, from `frontend`. Dependencies installed with `npm.cmd ci --offline --no-audit --no-fund`. An isolated backend with V10 and PostgreSQL 18.6 supplied `/v3/api-docs` over loopback to `npm.cmd run api:fetch` via VITE_API_TARGET.

| Command | Result |
| --- | --- |
| `npm.cmd test -- src/pages/student/StudentDiscover.test.tsx src/pages/company/OrgDashboard.test.tsx src/pages/institution/OfficeOverview.test.tsx` | Before the dashboard changes, 2 failed and 40 passed. Afterward, **42/42 passed** across the three rendered listing views. |
| `npm.cmd run api:gen`, then `git diff --exit-code -- src/api/schema.d.ts` against the implementation commit | Passed. OpenAPI 3.1.0 has 16 paths. Only the three item schemas gained a source label. Repeated generation produced the same SHA-256, `330f7d2cabc1a412d020c818e6d2c78c6d0e455254788d69c5120136c2516999`. |
| `npm.cmd run typecheck`, `npm.cmd run lint`, `npm.cmd test`, `npm.cmd run build` | All passed. **179/179 tests** across 20 files. |
| `npm.cmd run format:check` | Native mixed-ending Windows checkout reported 73 CRLF files. `npm.cmd run format:check -- --end-of-line auto` passed. Strict Prettier `--check .` passed on the LF export from `git -c core.autocrlf=false archive --format=zip --output=<temporary-zip> a4c8278 frontend`. |

Component tests consumed typed API fixtures; separate PostgreSQL and OpenAPI checks verified the real response fields. Browser end-to-end draft publication awaits #18/#20, report intake awaits #37, and moderator UI actions await #39. Hosted CI and teammate review remain pending.

<a id="te-16"></a>

### TE-16 — Listing lifecycle, #19 (historical alias #61)

December 8, 2026, Windows PowerShell. Fetched main `0397d98f6316d74033941866d985c0acd391c9e0`. Tested code and generated contract at local commit `62c6e7fba2bdc749aa32c49c74ff4112886d7527` on `gabriel/issue-19-listing-lifecycle`. See the [Figure 4 matrix and service contract](../listings/lifecycle.md).

| Check | Procedure and observed result |
| --- | --- |
| Regression baseline | An initial compile caught a BOM in a newly written test. After correcting the encoding, `./mvnw.cmd -o -q '-Dtest=ListingLifecycleIntegrationTest' test` failed at test compilation because the baseline lacked ListingLifecycleService and ListingStatus. |
| Focused backend | From `backend`, `.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ListingLifecycle*Test' test` passed **89/89**. The 70 unit cases cover every action from every state. The 19 integration cases use synthetic persisted rows. |
| Normal backend | `.\mvnw.cmd --batch-mode --no-transfer-progress clean verify` passed **201/201**. Surefire reported 25 suites, zero failures, errors or skips. Temurin 25.0.5.1+2, Spring Boot 4.1.2, Docker Desktop engine 29.5.2 and disposable PostgreSQL 18.6. The process selected Java 25 via JAVA_HOME and cleared the inherited DEBUG setting. The upgrade test retained the V5 audit action and applied through V9. |
| Contract and frontend | From `frontend`, `npm.cmd ci --no-audit --no-fund`, `npm.cmd run api:fetch` from a loopback backend, and `npm.cmd run api:gen`. OpenAPI 3.1.0 has 16 paths. The audit action enum gains three values. Type generation repeated byte-identically. `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd test` (**177/177** in 20 files), and `npm.cmd run build` passed on Node 24.16.0 and npm 11.13.0. |
| Formatting | Native `npm.cmd run format:check` reported 81 files with CRLF endings. `npm.cmd run format:check -- --end-of-line auto` passed. The same installed Prettier with `--check .` passed on a temporary LF copy of the tracked frontend. |

The fixed-clock cases exercise public service commands, persisted status and dates, and the discovery query before and after transitions. The scheduler case runs a one-second test cron and observes the database until closure. Three contention tests observe the PostgreSQL lock wait before another transaction renews, hides, or revokes a moderator role. The audit failure case forces a real database constraint violation and verifies that visibility and state roll back. The positive direct-publication case injects a test-only policy. In production, the absent #17 provider sends submissions to review.

Automated review identified the V8-specific upgrade assertion and a lookup that could reveal another publisher's listing. The tested revision updates the migration check, scopes the owner lookup, and rechecks moderator authority after waiting for the listing. The UI verification covers the audit reader. End-to-end publishing (#18/#20), trust decisions (#17), reporting and moderation (#37/#39), paired team review of authorization, and hosted CI remain pending.

#### Review of ownership and expired clearance · December 8, 2026

The reviewed range was `0397d98..4c92eeb`. The backend and frontend Git tree IDs at `4c92eeb` exactly matched tested commit `62c6e7f`. The eight-file documentation commit added the lifecycle contract and implementation plan and updated the development log, status, traceability, midterm index, authorization matrix and this evidence register. The saved Maven summaries confirm the earlier 89 focused and 201 full tests passed on that code.

On the additional case where a hidden listing had expired **and** the poster had lost membership, the authorized moderator's clearance returned 403 on the reviewed code. The focused regression failed before the fix. After the fix it verified CLOSED, preserved dates, an empty feed and exactly one LISTING_CLEARED with actor, target and timestamp. Audit insertion failure leaves the listing HIDDEN. A future-dated clearance still requires an eligible publisher. The team transfer regression exercises the former and successor team owners against the same listing. The [ownership decision for Gabriel](../listings/lifecycle.md#ownership-trust-and-time) remains open.

Rerun on the corrected sources, using the same Windows Java 25 / PostgreSQL 18.6 Testcontainers environment as above. Relative to `4c92eeb`, the changed backend blobs are `b1c3cd2d486799c8afd662d952e113e5f970c7a0` (service) and `ee83db2a13ac338228cd8e1c928213e60b88cd4b` (integration test).

| Command | Result |
| --- | --- |
| `.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ListingLifecycle*Test,DiscoveryFeedIntegrationTest' test` | 93/93 passed, including 3 discovery tests |
| `.\mvnw.cmd --batch-mode --no-transfer-progress clean verify` | 202/202 passed, zero failures, errors or skips |
| `npm.cmd test` from `frontend` | 177/177 passed in 20 files |

<a id="te-00"></a>

### TE-00 — Main source inventory

- **Date / SHA:** observed 2026-10-26; `1714e5e0f000f9ad4a2ff6a00bf71c2e14fc5b18`.
- **Environment:** local Git object inspection of fetched remote refs; no runtime.
- **Procedure:** `git rev-parse origin/main`; `git ls-tree -r --name-only origin/main`; inspect backend source/configuration and test files using `git show origin/main:<path>`.
- **Expected:** distinguish implemented code from package and directory placeholders; identify which runtime tests are supportable.
- **Actual:** repository, Spring Boot/error-handler/test scaffolding and Compose/Docker support exist. Frontend, end-to-end and load-test directories are placeholders. Domain packages contain package-info files; authentication, business flows, migration files and Actions workflow are absent on main.
- **Source:** [immutable main tree](https://github.com/1uismar33r0/Colegio_Connect/tree/1714e5e0f000f9ad4a2ff6a00bf71c2e14fc5b18).
- **Result:** **Pass** for inventory. **Limitations:** code presence is not runtime correctness; all referenced unimplemented feature tests are **Not run**. A planned test ID is not a test file.

<a id="te-01"></a>

### TE-01 — Repository foundation integration

- **Date / SHA:** observed 2026-10-26; PR #85 merged 2026-10-20T23:17:17Z; merge `638efe8522a0df0aec90411beaf9a58829c78428`, present in baseline main.
- **Environment / procedure:** inspect PR state/files, main tree, contribution rules, templates and CODEOWNERS.
- **Expected:** merged repository scaffolding with review/test expectations documented.
- **Actual:** scaffolding and instructions are merged; PR explicitly leaves protection, required CI and future security-sensitive CODEOWNERS paths outstanding. PR review/check arrays are empty.
- **Source:** [PR #85](https://github.com/1uismar33r0/Colegio_Connect/pull/85), [foundation commit](https://github.com/1uismar33r0/Colegio_Connect/tree/638efe8522a0df0aec90411beaf9a58829c78428).
- **Result:** **Pass** for integration inventory. **Limitations:** neither #1 acceptance criterion is verified by documents or merge state; see TE-02.

<a id="te-02"></a>

### TE-02 — Branch enforcement visibility

- **Date / SHA:** observed 2026-10-26; main `1714e5e0f000f9ad4a2ff6a00bf71c2e14fc5b18`; policy is repository state, not encoded in this commit.
- **Environment / procedure:** authenticated GitHub API reads for branches, rulesets and main protection. No direct push, bypass or deliberately failing merge attempted.
- **Expected:** direct pushes blocked; PR requires another member's approval and green required CI; failing check blocks merge.
- **Actual:** branch response says `protected=false`; rulesets returns HTTP 403 with plan restriction; main protection returns HTTP 404 and authenticated account lacks administrator access. No enforceable approval/CI configuration was demonstrated.
- **Source:** [branches API](https://api.github.com/repos/1uismar33r0/Colegio_Connect/branches), [rulesets API](https://api.github.com/repos/1uismar33r0/Colegio_Connect/rulesets), [protection API](https://api.github.com/repos/1uismar33r0/Colegio_Connect/branches/main/protection); captured `branches-flat.json`, `rulesets-live.json`, `protection-live.json`.
- **Result:** **Blocked**. **Limitations:** restricted API visibility prevents claiming that every possible rule was verified absent. Administrator/plan resolution and a safe enforcement verification are required for #1 and #2 acceptance.

<a id="te-03"></a>

### TE-03 — Hosted CI on the CI branch

- **Date / SHAs:** 2026-10-26, jobs complete between 02:58:14Z and 02:58:36Z. PR #89 head is `58089c4d4fdcef14d827dc64727ba02afcb76a22`; push run checks out this head. PR run checks out synthetic merge **`b4740d49699e302f9f9c18b24e0b5887173db27a`**, combining that head with base `1714e5e0f000f9ad4a2ff6a00bf71c2e14fc5b18`.
- **Environment:** GitHub-hosted `ubuntu-latest`, Temurin Java 25, Maven wrapper, Docker; workflow pinned action references are in the source.
- **Procedure:** inspect live run/job metadata and downloaded logs. Backend executes `./mvnw --batch-mode --no-transfer-progress verify`; Container executes `docker compose --env-file .env.example config --quiet` and `docker build --tag colegio-connect:<checked-out-SHA> backend`; CI Gate requires Backend and Container success.
- **Expected:** each job succeeds for push and pull_request, backend has no test failures, Compose validates and image builds.
- **Actual:** **six successful check records across two runs**, with Backend, Container and CI Gate on each. Each Backend log reports **3 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**. One context test and two error-handler tests are reported. Container succeeds; no Compose runtime startup is performed by this workflow.
- **Source:** [push run 40261670993](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/40261670993), [PR run 40261679810](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/40261679810), [workflow at branch SHA](https://github.com/1uismar33r0/Colegio_Connect/blob/58089c4d4fdcef14d827dc64727ba02afcb76a22/.github/workflows/ci.yml), [PR #89](https://github.com/1uismar33r0/Colegio_Connect/pull/89); captured run logs and job JSON.
- **Result:** **Pass** for these jobs on these revisions. **Historical limitation (superseded on 2026-11-04):** at the October 26 observation, #89 was open and the workflow was absent from main. PR #89 merged on October 30, and #88's later CI run `41129604255` covered the database revision. No frontend checks, authenticated workflow tests, 20-scenario acceptance suite, deployed load/security/accessibility tests, OpenAPI artifact upload, or enforced required-status proof follows from these October 26 runs. Main-only image artifact steps were not exercised by these two branch/PR runs.

| Run / event | Backend | Container | CI Gate |
| --- | --- | --- | --- |
| 40261670993 / push | [Pass](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/40261670993/job/121375180310) | [Pass](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/40261670993/job/121375180535) | [Pass](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/40261670993/job/121375376724) |
| 40261679810 / pull_request | [Pass](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/40261679810/job/121375206096) | [Pass](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/40261679810/job/121375206004) | [Pass](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/40261679810/job/121375369396) |

<a id="te-04"></a>

### TE-04 — Historical Docker development verification

- **Date / SHA:** historical 2026-10-21 work; observed 2026-10-26. PR #87 head `233485c2458885456a9dcc593b927e5382d5689e`, merge `1714e5e0f000f9ad4a2ff6a00bf71c2e14fc5b18`. The PR identifies the work; each local runtime log is not independently SHA-stamped.
- **Environment:** author-reported Docker Desktop Engine 29.5.2, Linux containers, Java 25 backend, PostgreSQL 18.6, Mailpit 1.31.5; occupied local ports required `POSTGRES_PORT=5433`, `BACKEND_PORT=18080`.
- **Procedure:** author reports Compose config validation, multi-stage image build, startup and health probes, `/actuator/health`, `/v3/api-docs`, database connectivity, database container restart, persistence check, backend recovery, Maven test/package and log review. Local session reconstruction corroborates the described work; this is historical evidence, not an A1 rerun.
- **Expected:** development services healthy; health returns UP; OpenAPI served; PostgreSQL connection and empty Flyway history available; same database persists across restart.
- **Actual:** reported all checks pass; OpenAPI 3.1.0 served; PostgreSQL system identifier `7699155642147938347` unchanged across restart; Flyway history exists with **zero rows / zero migrations**; backend returns UP. Three Maven tests passed. PR discussion includes teammate corroboration of healthy services.
- **Source:** [PR #87 verification and discussion](https://github.com/1uismar33r0/Colegio_Connect/pull/87), captured historical session summaries. PR is merged although its description retains old draft/stacked wording.
- **Result:** **Pass** (**historical author-reported**, with teammate corroboration). **Limitations:** no fresh clean-machine reproduction; no schema migration correctness; no elapsed recovery measurement or representative application-data no-loss proof. Therefore I16 is **Not run** at its full target. The review API has no formal review record for #87; a checked DoD box is not such a record.

<a id="te-05"></a>

### TE-05 — Historical backend tests and recorded review

- **Date / SHA:** formal approval 2026-10-21T16:37:43Z at `8e51f1f6f45f9d5f69d258cf9cc249da201f1423`; PR #86 merged as `39f6624077082be98a4abd98aaf6444c021be80c`. Observed 2026-10-26.
- **Environment / procedure:** reviewer reports Java 25 test/build execution and stacked Docker integration checks. Inspect PR review and historical local summaries; do not rerun application tests for this documentation change.
- **Expected:** skeleton tests/build pass and another team member reviews the current head.
- **Actual:** Gabriel (`DCGabriel10`) records APPROVED with tests **3/3** passing, successful build and Docker/PostgreSQL/health verification. Local Surefire reports dated 2026-10-21 were recovered, but do not encode a source SHA and cannot independently establish the tested revision.
- **Source:** [PR #86 review](https://github.com/1uismar33r0/Colegio_Connect/pull/86), [test sources at reviewed SHA](https://github.com/1uismar33r0/Colegio_Connect/tree/8e51f1f6f45f9d5f69d258cf9cc249da201f1423/backend/src/test), historical summaries and local Surefire files.
- **Result:** **Pass** for recorded approval and historical reviewer-reported tests. **Limitations:** no CI check records on #86; historical Surefire files are not current results; no OpenAPI artifact publishing evidence. Modern observed CI is separately TE-03.

<a id="te-06"></a>

### TE-06 — Database baseline evidence gap

- **Date / SHA:** PR #88 observed 2026-10-26 at `af24f8987df1a4048af4b9b4789a9582f816fc85`; exact local test execution timestamp is not supplied in the PR body.
- **Environment / procedure:** inspect migration, JPA entities/repositories, Testcontainers configuration, `contextLoads`, PR checks and author verification. Author reports `./mvnw test` using PostgreSQL 18.6 Testcontainers, Flyway and Hibernate `ddl-auto=validate`.
- **Expected:** V1 applies to an empty database in CI and schema matches the approved identity model; entities validate against migration.
- **Actual:** source contains V1, four JPA entities, three repository interfaces (User, EmailCode and RoleAssignment), and real-database test configuration. Author reports 3 tests pass and all four entities validate. **No CI checks and no reviews** are returned for PR #88. Role identifier discrepancy appears in TE-07.
- **Source:** [PR #88](https://github.com/1uismar33r0/Colegio_Connect/pull/88), [database branch tree](https://github.com/1uismar33r0/Colegio_Connect/tree/af24f8987df1a4048af4b9b4789a9582f816fc85/backend/src).
- **Result:** **Historical gap resolved on 2026-10-30.** The October 26 record correctly described an unmerged branch. PR #88 later merged with successful Backend, Container, and CI Gate checks in run `41129604255`; the closed Issue #6 records application of V1 to an empty PostgreSQL 18.6 database and Hibernate validation. This record does not prove future migrations or role-contract changes correct; each requires its own evidence.

<a id="te-07"></a>

### TE-07 — Role identifier contract comparison

- **Date / SHA:** observed 2026-10-26; database SHA `af24f8987df1a4048af4b9b4789a9582f816fc85`; issue #9 snapshot same date.
- **Environment / procedure:** compare #9 task enum identifiers with `organizations/entity/Role.java` and migration role CHECK values.
- **Expected:** role naming contract agrees or a reviewed explicit mapping explains the correspondence without changing approved capabilities.
- **Actual:** #9 specifies `STUDENT`, `FACULTY_OFFICE_DEPT`, `EXTERNAL_COMPANY`, `ADMIN_MODERATOR`; database uses `STUDENT`, `INSTITUTIONAL`, `COMPANY`, `MODERATOR`. No reviewed mapping was found.
- **Source:** [issue #9](https://github.com/1uismar33r0/Colegio_Connect/issues/9), [Role.java](https://github.com/1uismar33r0/Colegio_Connect/blob/af24f8987df1a4048af4b9b4789a9582f816fc85/backend/src/main/java/com/colegioconnect/organizations/entity/Role.java).
- **Result:** **Fail** for literal contract agreement. **Limitations:** this is an unresolved naming/requirements discrepancy, not proof of an exploitable application defect. No implemented authorization flow was tested. Preserve two account types and four roles while resolving the identifiers.

<a id="te-08"></a>

### TE-08 — Frontend branch inventory

- **Date / SHA:** observed 2026-10-26; `b456f772ac7a307f165a0379be025af3d8d2b00d`.
- **Environment / procedure:** `git ls-tree -r --name-only origin/Issue-13-Wireframes`; inspect HTML and frontend manifest availability.
- **Expected:** identify exact progress toward #13's CI build and reviewed wireframes criteria.
- **Actual:** `docs/colegio-connect-wireframes.html` exists; `frontend/.gitkeep` remains. No React/TypeScript app/package/build or evidence of team/advisor review is present in inspected sources.
- **Source:** [wireframe HTML at branch SHA](https://github.com/1uismar33r0/Colegio_Connect/blob/b456f772ac7a307f165a0379be025af3d8d2b00d/docs/colegio-connect-wireframes.html).
- **Result:** **Pass** for inventory. **Limitations:** app-build and review acceptance tests are **Not run**; exploratory HTML does not demonstrate WCAG compliance or production behavior.


<a id="te-10"></a>

### TE-10 — Register, verify and login screens (#14)

- **Date / SHA:** 2026-11-07; branch `feat/issue-14-auth-screens`, based on main `e5cc181b3ebcf7b5cb1050547c1d82922068c064`.
- **Environment:** Windows 11, Node via `frontend/` npm scripts, Vitest 5.1 with jsdom and axe-core 4.14; local Docker Compose stack (backend, PostgreSQL 18.6, Mailpit) for the API check. The running backend image was built 2026-11-04 and was not rebuilt from this revision.
- **Procedure:** in `frontend/`: `npm run typecheck`, `npm run lint`, `npx prettier --check src`, `npx vitest run`, `npm run build`. API contract check: with curl and a cookie jar against `http://localhost:8080/api/auth`, seed CSRF, then call register (non-UPRM, new, duplicate), login while unverified, resend inside the cooldown, verify with a wrong and a malformed code, read the code for the synthetic `issue14.<timestamp>@upr.edu` account from the Mailpit API, verify, login with a wrong and the right password, and `GET /me`.
- **Expected:** all checks pass; page tests cover success, client validation, backend field errors, 409, 401/403/429 login responses, unverified redirect, invalid/expired code, resend success/429/cooldown, keyboard-only registration and axe with no violations in initial and error states; live API status codes and `detail` texts match the ones the screens branch on.
- **Actual:** typecheck, lint, format and build pass; 9 test files / 51 tests pass (25 new across `Register`, `Verify`, `Login` and `validation`). API: 400 non-UPRM, 201 with `Content-Length: 0`, 409 duplicate, 403 "Verify your email before logging in.", 429 "Wait a minute before requesting a new code.", 400 "Invalid or expired code. Request a new one.", 400 field error for code shape, 204 verify, 401 wrong password, 200 login and 200 `/me` for the new account.
- **Source:** this branch's diff; test files under `frontend/src/pages/*.test.tsx` and `frontend/src/auth/validation.test.ts`.
- **Result:** **Pass** for the stated procedure. **Limitations:** axe runs in jsdom with `color-contrast` disabled (as in `AppLayout.test.tsx`); contrast, real-browser keyboard behaviour and screen-reader output were not checked in a browser. The API check exercised the same requests the screens send, not the rendered UI driving a browser. Expired-code (10 min) and hourly resend limits were not waited out; the backend returns the same messages, which the screens display. Team review and CI on the PR remain pending.
- **Follow-up 2026-11-08 (review on PR #116):** delivery messages reworded so they no longer promise the email arrived; `safeReturnPath` now also rejects backslashes, whitespace and control characters. Same checks rerun: typecheck, lint, build pass; 10 files / 67 tests pass (adds `flowState.test.ts` and a backslash case in `Login.test.tsx`). PR #116's first CI run (Backend, Container, Frontend, CI Gate) passed before these changes.

<a id="te-09"></a>

### TE-09 — Issue #15 audit foundation reconciliation

- **Date / SHA:** 2026-11-08; authoritative base `e5cc181b3ebcf7b5cb1050547c1d82922068c064`; transaction implementation `132413bb8076371285cdee5a7bd18f6a92871278`; protected query implementation `c0b01a7afc6c8b61eb4ec1cc44259c78658378d8`.
- **Environment:** Windows; Temurin Java `25.0.5+8`; Spring Boot `4.1.2`; Docker Desktop `29.5.2`; PostgreSQL `18.6` through Testcontainers.
- **Procedure:** establish a clean 30-test baseline; execute TDD RED/GREEN for `AuditServiceIntegrationTest` and `AuditControllerIntegrationTest`; run focused audit/error-handler tests; run `mvnw.cmd clean verify`. Inspect PR #99's full history, PR #98 dependency, every fetched remote branch for audit code, and PR #115 notification logging.
- **Expected:** controlled actor/action/target/time rows join the caller's transaction; rollback and missing transaction leave no row; only a current persisted moderator can read bounded newest-first pages; same-session suspension/role revocation denies access; response excludes sensitive/free-form data; endpoint appears in OpenAPI.
- **Actual:** transaction RED failed compilation on missing audit types; endpoint RED produced absent-route/OpenAPI failures. The first endpoint GREEN run exposed method-security denials incorrectly mapped to 500; the narrow 403 mapping corrected the root cause. Final focused run: 13 tests, zero failures/errors/skips. Final pre-documentation clean verification: 41 tests, zero failures/errors/skips; `BUILD SUCCESS`.
- **Source:** [Issue #15 engineering record](../gabriel/security/issue-15-audit-foundation.md), implementation commits above, and [Issue #15](https://github.com/1uismar33r0/Colegio_Connect/issues/15).
- **Result:** **Pass** for the branch foundation and current read contract. **Limitations:** PR/team review, hosted CI, and merge remain pending; no owning business action emits an event yet; final I8 and AC1 are not accepted; database-level append-only enforcement and actor-retention policy remain unresolved.

<a id="te-13"></a>

## TE-13 — Notification review fixes (#11, PR #115)

- **Date / SHA:** 2026-11-09; branch `feat/issue-11-notifications`, follow-up to `3eb0a11` (the commit containing this record).
- **Environment:** Windows 11, JDK 25.0.4.1, Maven wrapper, Docker 29.9.2 with Testcontainers PostgreSQL 18.6; local Compose stack (backend rebuilt from this branch, PostgreSQL, Mailpit).
- **Procedure:** `./mvnw -B verify` in `backend/`; list `BOOT-INF/classes/.../notifications/` in the built jar. Live: curl register → code from Mailpit API → verify; stop Mailpit, register a second synthetic `@upr.edu` account, inspect `docker logs` for the delivery line and any full address; start Mailpit, wait 62 s, resend → code from Mailpit → verify.
- **Expected:** review findings closed: (1) delivery failures log only masked addresses and propagate no provider exception; (2) the fake sender is absent from the packaged jar; (3) email is sent only after commit, a rolled-back transaction sends nothing, and a delivery failure leaves a recoverable account.
- **Actual:** 41 tests pass (34 before), including MailSendException messages with two addresses (logs show only `s***@upr.edu` / `o***@upr.edu`; thrown `EmailDeliveryException` has no cause and no address), first-line summary of multi-line provider errors, delivery failure → 201 then resend → 202 and delivered, rollback → no email, commit → email, and the default context holding exactly one `SmtpEmailSender`. Jar contains no `FakeEmailSender`. Live: 201/204 with Mailpit up; with Mailpit down register returned 201, one FAILURE line with `to=i***@upr.edu`, 0 occurrences of the full address in backend logs; after restart resend 202, code delivered, verify 204.
- **Result:** **Pass** for the stated procedure. **Limitations:** delivery remains synchronous within the request after commit, with no retry or outbox; a user whose email failed must wait for the 60 s cooldown. Spring Boot's own `MailHealthIndicator` logs connection stack traces when Mailpit is down; they contained no recipient addresses. Startup failure with `app.mail.provider=fake` is inferred from bean wiring, not run. Team review and CI on the PR remain pending.



## Indicator evidence plan

The target column reproduces Table 4 (PDF p.7) with whitespace normalized and indicator IDs normalized from `I. 1` to `I1`. Timing is retained. Each `IND-I<n>` is a planned evidence record. For **every row**, date is the 2026-10-26 planning snapshot, execution SHA/environment are **not selected**, actual result is **no complete target evidence**, and result is **Not run**. Once executed, replace those fields with exact deployed/tested SHA, timestamp, environment and immutable logs. TE-03's three skeleton tests do not satisfy any full indicator.

| Test ID / objective / weeks | Exact approved target | Procedure, environment and evidence required | Canonical issue coverage |
| --- | --- | --- | --- |
| IND-I1 / O1 / 4, 6, 8 | All 6 categories can be created, published, found, filtered, and opened. | Seed authorized users for all publisher types; exercise create/publish/find/filter/open for job, internship, COOP, research position, research participation and capstone. Record Playwright assertions, dataset, source labels and every Figure 4 legal/illegal lifecycle transition. | #17–#22, #54 |
| IND-I2 / O1 / 4, 6, 8 | At least 18 predefined search and filter cases return only matching records (100% correct). | Freeze 18+ named input/expected-record cases before run; compare returned IDs for keyword, category, source, organization and deadline combinations with stable pagination. Retain fixtures and assertion report. | #21, #22, #54 |
| IND-I3 / O1 / 4, 6, 8 | 95% of discovery requests complete within 2 seconds, with a server error rate below 1%, under the test workload. | Run k6 against selected host with 25 concurrent VUs and reproducible synthetic 5,000+ listings, 1,000+ users, 50+ organizations. Record CPU, RAM, duration, dataset seed/counts, p95, server error rate and raw output. Issue #21 additionally says p95 < 2 s; retain that stricter issue criterion. | #4, #21, #25, #56 |
| IND-I4 / O1 / 4, 6, 8 | Save, unsave, and revisit work in all 6 categories. | Verified student saves/unsaves/revisits each category; assert ownership, persisted state and closed/hidden handling. Retain automated report and fixtures. | #23, #54 |
| IND-I5 / O2 / 2, 4, 6, 8 | 100% of registration attempts with non-UPRM emails and invalid or expired codes are rejected, and verification requests are rate limited. | Integration cases for non-UPRM addresses, invalid/expired/reused codes and rate/resend/attempt limits, with deterministic clock and fake email sender. Retain rejection/status and rate-limit assertions; no external identity provider. | #7, #11, #14, #54 |
| IND-I6 / O2 / 2, 4, 6, 8 | 100% of at least 10 negative-authorization tests pass (e.g., unapproved company publishing, cross-organization access, suspended-account actions, non-team member accepting sponsorship). | At least ten named server-side negative cases with role/status/org/ownership/team fixtures; test actual endpoints, unauthenticated/unverified callers and consent gates. Retain case count, expected 403/404 results and database no-change assertions. | #8–#10, #12, #16, #33, #52, #54 |
| IND-I7 / O2 / 4, 6, 8 | 0 private student fields appear in API responses during browsing, searching, saving, or unauthorized requests. | Define private fields; scan every listing/user response for browse/search/save and unauthorized cases across roles/orgs. Include chosen-field response snapshots and no company student-search access. Retain endpoint inventory and zero-leak report. | #21, #31, #33, #35, #54 |
| IND-I8 / O3 / 6, 8 | 100% of approvals, role changes, account restrictions, moderation actions, and sponsorship acceptances create an audit record with actor, action, target, and time. | Trigger every action class; inspect actor/action/target/time in same-transaction audit rows, with rollback/no-row tests for failed actions. Retain action-to-audit matrix and records with synthetic data. | #10, #15–#16, #19, #37, #39, #52, #54 |
| IND-I9 / O3 / 6, 8 | The report → hide → clear or remove workflow works end to end, including in a test environment with no UPRM office or department organization. | E2E branches for clear and remove, report threshold, moderation queue, restrictions and audit; repeat with zero UPRM office/department organizations. Retain fixtures, state assertions and recordings. | #17, #19, #37, #39, #54 |
| IND-I10 / O4 / 6, 8 | Company-originated route works end to end; the company receives only the data the student chose to share. | Approved company publishes call; student responds choosing a subset; assert company sees exactly shared fields and no other student's data. Retain E2E report and demo evidence. | #31, #33, #42, #54 |
| IND-I11 / O4 / 8 | Student-originated route works end to end; 0 private contact fields are exposed before acceptance. | Team publishes reviewed project; approved company expresses interest; scan public/company API payloads before acceptance and after decline; authorized member accepts; verify release/notifications/audit. Deny non-team member. Retain E2E and field-scan evidence. | #48, #50, #52, #54 |
| IND-I12 / O4 / 2, 6, 8 | 100% of required notifications (verification code, Express Interest received, request accepted or declined) are sent in test runs. | Execute each event, inspect fake-sender integration results and provider delivery logs with event/message correlation; count attempted/required and delivered/sent outcomes separately. Include approval notifications required by issue tasks. | #7, #11, #16, #40, #50, #52, #54 |
| IND-I13 / O5 / 8 | At least 20 core workflow scenarios complete with 0 unhandled server errors, and all required automated tests pass in CI. | Define 20+ deployed end-to-end scenarios covering I1–I17 and all roles; correlate server logs with run IDs; retain CI required-check results and reviewer/deployed SHA. Three skeleton tests are insufficient. | #2, #12, #54, #60 |
| IND-I14 / O5 / 4, 6, 8 | 0 unresolved High or Critical findings in the automated security scan. | OWASP ZAP authenticated context against deployed build; cover access paths, triage findings, rerun fixes and retain full report plus zero-open High/Critical list. ASVS L1 review supplements the scan. | #8, #26, #56 |
| IND-I15 / O5 / 4, 6, 8 | 0 unresolved Critical or Serious accessibility findings (WCAG 2.2 AA), and all primary workflows can be completed using only the keyboard. | axe-core on all primary pages/states plus manual keyboard task checklist for four roles, focus, labels, contrast and errors. Retain versions, findings, resolutions and completed manual checklist; automated axe alone is insufficient. | #13–#14, #20, #22, #28, #58 |
| IND-I16 / O5 / 8 | After a restart, the service is healthy within 5 minutes with no data loss. | Populate representative synthetic application records, snapshot counts/checksums, restart selected environment, time until healthy, compare records and backup/restore/persistent-volume behavior. Retain timestamps, health logs and before/after data proof. Issue #44 additionally requires < 5 min. | #3, #4, #44, #56 |
| IND-I17 / O5 / 8 | At least 6 representative users complete role-appropriate tasks with at least 80% overall task success. | Advisor-reviewed plan, consent, at least six representative participants and role task scripts. Record successes/attempts and aggregate ≥80%; anonymize user notes. Retain methodology, counts, issues/fixes, advisor review and role user guide. | #46, #58, #60 |

## Issue acceptance execution records

Every `TC-<canonical>-AC<n>` in [the central register](../project/traceability.md#canonical-issue-register) has the following initial record. This common record explicitly applies to all **67** IDs; it avoids treating issue acceptance as passed merely because a dependency or partial observation passed.

| Field | Initial value / required completion |
| --- | --- |
| Date | 2026-10-26 planning snapshot; record actual execution timestamp when run. |
| SHA | Not selected; pin implementation and test revisions, including synthetic PR merge when applicable. |
| Environment | Not selected; record local/CI/deployed environment, versions, database fixture and configuration. |
| Procedure | Exercise every clause of that ID's exact criterion using its issue tasks and applicable IND-I procedures. For artifact/review/delivery criteria inspect the actual artifact and dated approval/delivery record; for enforcement obtain administrator-visible configuration and safe rejection evidence. |
| Expected | Exact AC text in the register, including every compound clause. DoD additionally requires another member's review, CI success and OpenAPI update if API changed. |
| Actual | No complete, independent acceptance record for this ID. Partial observations TE-01–TE-08 are attributed in the corresponding issue section. |
| Source | Both linked issue bodies, applicable approved PDF pages, immutable implementation links, and the recorded evidence IDs. |
| Result | **Not run** as a complete acceptance procedure; #1/#2 enforcement and #6 CI are **Blocked** as detailed in TE-02/TE-06. |
| Limitations | Must not substitute scaffolding, dependency presence, task checkbox, merge, or an unrelated branch's green checks for the required observation. |

For #5 AC2, explicitly capture `/v3/api-docs` response **and** CI artifact publication/download at the tested SHA. For #6 AC1, start an empty PostgreSQL 18 database in CI and retain V1 application/validation logs. For #13 AC2, retain both team and advisor review records. For #60 AC1, retain report/presentation delivery date before the end of Fall 2026; drafting is not delivery.

<a id="te-09"></a>

## TE-09 — Coverage method and documentation validation

- **Date / SHA:** 2026-10-26; documentation branch based on main `1714e5e0f000f9ad4a2ff6a00bf71c2e14fc5b18`. The commit containing this record identifies the documentation revision; it is distinct from the application baseline and historical test SHAs.
- **Environment:** native PowerShell/text comparison with captured issue JSON and Git; no permanent validation dependency and no Windows helper scripts.
- **Procedure:** fetch all open issue pages; exclude PR entries; group identical titles into pairs; sort each pair by number; extract each body between `### Acceptance criteria` and `### Definition of done`; compare text case-sensitively; count checkbox entries; compare each entry to exactly one numbered register AC and stable test ID. Compare the complete descriptive paragraphs, tasks and DoD separately, retaining checkbox differences and assignees. Verify O1–O5, I1–I17, M1–M4 and exactly four approved figure references against the PDF; inspect links and run `git diff --check` on documentation changes.
- **Expected:** 42 pairs, 84 distinct issues, 67 canonical AC entries / 134 across both copies, 67 stable TC IDs, no omitted acceptance clause, 17 indicator records, unchanged application source.
- **Actual:** all 42 pairs have identical acceptance wording and descriptions; #5/#32 have five task checkbox differences; all other paired bodies match. Only canonical #5/#6 have GitHub assignee `Massinl`. The register contains every exact description, criterion and task. Final checks passed for 42 sections, 67 criteria, 167 tasks, 17 indicators, all required files, local links/anchors, source references, checksum, documentation scope and secret patterns; see the [A1 execution record](../superpowers/plans/2026-10-26-a1-documentation-baseline.md).
- **Source:** dated GitHub issue sources linked in each register section; captured `issue-pairs.json` / `issues-flat.json`; approved PDF checksum in traceability; this documentation diff.
- **Result:** **Pass** for documentation coverage and consistency; independent review findings corrected and checks rerun. Team review/integration remain pending. **Limitations:** this is documentation coverage, not feature correctness or indicator acceptance. Snapshots are working audit inputs; GitHub/PDF links provide the reviewable sources. GitHub metadata may change after capture.

Reproduction outline (run from an audit workspace with a freshly captured issue export; no repository script needs installation):

```powershell
$pages = gh api --paginate --slurp 'repos/1uismar33r0/Colegio_Connect/issues?state=open&per_page=100' | ConvertFrom-Json
$issueData = @($pages | ForEach-Object { $_ | ForEach-Object { $_ } })
$issues = @($issueData | Where-Object { -not $_.pull_request })
$groups = @($issues | Group-Object title)
$criterionCount = 0
foreach ($group in $groups) {
    if ($group.Count -ne 2) { throw "Expected pair: $($group.Name)" }
    $pair = @($group.Group | Sort-Object number)
    $canonical = [regex]::Match($pair[0].body, '(?s)### Acceptance criteria\s*(.*?)\s*### Definition of done').Groups[1].Value
    $alias = [regex]::Match($pair[1].body, '(?s)### Acceptance criteria\s*(.*?)\s*### Definition of done').Groups[1].Value
    if ($canonical -cne $alias) { throw "Acceptance differs: $($pair.number -join ', ')" }
    $criterionCount += [regex]::Matches($canonical, '(?m)^- \[[ x]\] ').Count
}
[pscustomobject]@{ Issues = $issues.Count; Pairs = $groups.Count; CanonicalAC = $criterionCount; BothCopiesAC = 2 * $criterionCount }
```

At the captured snapshot this produces **84 / 42 / 67 / 134**. Recheck before later acceptance because issue bodies and repository state can change. Exact-document comparison must also check all criterion text, not only these counts.

<a id="te-11"></a>

## TE-11 - Issue #12 negative-authorization harness reconciliation

- **Date / SHA:** 2026-11-07; authoritative base `e5cc181b3ebcf7b5cb1050547c1d82922068c064`; harness implementation `92fadc467db5a85dcea5c03fc3456e6d38936999` on `gabriel/issue-12-negative-auth-reconciliation`.
- **Environment:** Windows; Temurin Java `25.0.5+8`; Spring Boot `4.1.2`; Maven Wrapper; Docker Desktop `29.5.2`; PostgreSQL `18.6` through Testcontainers; synthetic users and organizations only.
- **Procedure:** compare original PR #100 head `52352763d0f01e1b8bb9f87e1ec843bb357c2c6b` with current main and merged PR #111/#112 contracts; refactor existing authentication and authorization-policy tests to inherit the test-only harness; verify the missing harness fails compilation first; run `mvnw.cmd -Dtest=AuthIntegrationTest,AuthorizationPolicyIntegrationTest test`; run `mvnw.cmd clean verify`; inspect the production-source diff.
- **Expected:** the two existing consumer classes use reusable user/status/organization/role/session fixtures; all 20 focused tests and the complete backend suite pass; production source, migrations, endpoints, and OpenAPI remain unchanged.
- **Actual:** RED failed for the missing `NegativeAuthorizationTestHarness` and intended helper symbols. After implementation, `AuthIntegrationTest` passed 12 and `AuthorizationPolicyIntegrationTest` passed 8, with zero failures/errors/skips. Clean verification passed 30 tests with zero failures/errors/skips and Maven `BUILD SUCCESS`. Only three backend test files changed in the implementation commit.
- **Source:** [Gabriel's Issue #12 engineering record](../gabriel/security/issue-12-negative-authorization.md), [canonical Issue #12](https://github.com/1uismar33r0/Colegio_Connect/issues/12), [original PR #100](https://github.com/1uismar33r0/Colegio_Connect/pull/100), [reconciliation PR #118](https://github.com/1uismar33r0/Colegio_Connect/pull/118), and implementation commit `92fadc467db5a85dcea5c03fc3456e6d38936999`.
- **Result:** **Pass** for branch-local harness implementation and current supported-case verification. PR #118 run `42445314730` passed Backend, Frontend, Container, and CI Gate at head `203a424`. **Limitations:** AC1 requires merge and teammate review is pending; later documentation-only heads must retain green CI. This does not accept final indicator I6: business endpoints for publishing, ownership, consent, moderation, and sponsorship are not yet available on the inspected baseline.

<a id="te-12"></a>

## TE-12 — Gabriel authorization, audit, and company consolidation

- **Date / revision:** 2026-11-10; `main` base `e5cc181b3ebcf7b5cb1050547c1d82922068c064`; combined #118/#119/#120 code and upgrade test at `5c29336aca5df4804bd84149d6f5b84da96fcfc0`. This is the local surviving #119 branch before publication, not a main merge.
- **Environment:** Windows; Temurin Java `25.0.5+8`; Spring Boot `4.1.2`; Maven Wrapper; Docker Desktop `29.5.2`; PostgreSQL `18.6` through disposable Testcontainers; Node `24.16.0`; synthetic data.
- **Procedure / result:** `backend/.\mvnw.cmd -Dtest=AuditServiceIntegrationTest,AuditControllerIntegrationTest test` passed 11/11 before consolidation; the #118/#119 focused four-class run passed 31/31; the first #118/#119/#120 full `backend/.\mvnw.cmd clean verify` passed 63/63. A new isolated Flyway test applied V1–V3, inserted synthetic identity/organization/role rows, applied V4–V5, and verified unchanged identifiers/roles, pending status, new decision column, and audit insert; its focused run passed 1/1. Final `backend/.\mvnw.cmd clean verify` at `5c29336` passed **64/64**, zero failures/errors/skips, `BUILD SUCCESS`.
- **Frontend and infrastructure:** `npm.cmd ci`, `npm.cmd run lint`, `typecheck`, `test` (22/22), `api:gen`, and `build` exited 0. The generated schema's normalized blob matched the committed schema, so no API type change was staged. `docker compose --env-file .env.example config --quiet` and `docker build --tag colegio-connect:gabriel-consolidation-5c29336 backend` exited 0. The image build skips tests; Maven verification above is separate.
- **Local formatting limitation:** The unmodified `npm.cmd run format:check` failed on Windows line endings and an ignored `frontend/test-results/.last-run.json`. A read-only Prettier check with `--end-of-line auto` and both `.prettierignore` and repository `.gitignore` passed. Linux hosted CI is required for the unchanged canonical formatting command. `npm ci` also reported 11 moderate dependency advisories; no dependency change was made in this consolidation.
- **Coverage and limits:** Tests exercise real server sessions, 403 denial, persisted moderator revocation, audit persistence/rollback, company approval/rejection, row-lock concurrency, pending queue, clean-schema migration through V5, and a V1–V3 upgrade. The audit-failure rollback test substitutes the audit service and does not simulate a database failure after an actual insert. There is no complete company registration/publishing flow or universal role-revocation policy. `/api/auth/me` still omits roles. Hosted CI at the consolidated head and another team member's review are pending; no issue or indicator is accepted by this local run alone.

- **November 10 review correction:** A reviewer found that timestamp-only ordering could repeat or skip events across offset pages when timestamps tie. At code commit `80213929a0253ce99e25b5ddc48733dbcc4eca6c`, a new PostgreSQL/MockMvc test inserted three fixed IDs at an identical timestamp and failed as expected (`...003` expected on page 0, `...001` returned). Ordering by `occurred_at DESC, id DESC` fixed the case. `AuditControllerIntegrationTest` then passed 9/9; `backend/.\mvnw.cmd clean verify` passed **65/65**, zero failures/errors/skips, `BUILD SUCCESS`. Frontend lint, typecheck, 22/22 tests, and production build also passed at this working tree. The earlier `64/64` record remains the pre-fix checkpoint. No throughput or latency measurement follows from these functional tests.
- **Published checkpoint:** PR #119 head `4a21068774d4da2b9d373dabf46eeb7fdcc28654` passed [hosted CI run 42895043656](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/42895043656): Backend, Frontend, Container, and CI Gate succeeded. This verifies the published pre-documentation-follow-up head; team review and main integration remain pending. Stacked PR #120 was marked merged into #119, not into `main`.

<a id="te-14"></a>

## TE-14 — Issue #122 role home pages, admin pages and login code

Number note: TE-13 is used on main for #11 and by open PR #123, and TE-15 by open PR #126, so this record uses TE-14.

- **Scope:**
  - the four role home screens from the core wireframes (`docs/Wireframes` on `Issue-13-Wireframes` at `182d6d6`), with the shared sidebar shell and section placeholders
  - admin all-access in the route guards (team decision of 2026-11-07: administrator = `MODERATOR`)
  - the Dashboard notice for accounts without roles
  - the administrator pages on real endpoints: Review queue (`GET /api/admin/organizations/pending`), Accounts (`/api/admin/role-assignments`) and Audit log (`GET /api/admin/audit-events`)
  - `Login.tsx` detecting unverified accounts by `problem.code === 'EMAIL_NOT_VERIFIED'` instead of the message text
- **Data sources:**
  - **Runs 1–2:** the student, office and company pages used the mock API through a proposed contract (`frontend/src/api/contracts.ts`, now deleted). The admin pages used real endpoints through `frontend/src/api/admin.ts`.
  - **Run 3:** all four areas call real endpoints through the typed client, using generated OpenAPI types (`roleData.ts`, `admin.ts`). `frontend/src/test/mockApi.ts` only stands in for the backend inside component tests.
  - All data is synthetic.
- **Run 1, 2026-11-10, mock only:** branch `feat/issue-122-role-pages` from `main` at `5ff99744`, commit `94fd9fa`; Windows 11, Node `24.16.0`, Vitest `5.1.0` (jsdom), axe-core `4.14`.
  - Baseline before the change: 5 files and 22 tests passed.
  - After: typecheck, lint, Prettier (`--end-of-line auto`) and build exited 0; **12 files and 84 tests passed**.
- **Run 2, 2026-11-10:** `main` at `18ae2ba` merged into the branch (#115, #116, #124, #125).
  - **Merge:** it conflicted only in `router.tsx`, `index.css` and `traceability.md`, where both sides had added content next to each other. After resolving, 17 files and 129 tests passed.
  - **OpenAPI:** the local Compose backend image was rebuilt from that code. `npm run api:fetch` saved 11 paths, and `npm run api:gen` regenerated `schema.d.ts`; the diff only adds content (`UserResponse.roles`, the role-assignment, pending-company and audit schemas).
  - **Frontend checks:** typecheck, lint, Prettier (`--end-of-line auto`) and build exited 0. **`npx vitest run`: 20 files and 157 tests passed**, 0 failed. New or changed suites:
    - `ReviewQueue.test.tsx`: pending companies, paging, 403 without retry, 500 with retry, axe
    - `RoleManagement.test.tsx`: user-ID validation and focus, lookup with `?userId=`, revoke with confirmation and cancel, the backend's 400/404/409 messages, generic 500, required organization for `INSTITUTIONAL`, axe
    - `AuditLog.test.tsx`: readable rows, a "Manage roles" link for account targets only, axe
    - `admin.test.ts`: real paths, query strings, methods, CSRF header and an empty 204, through the real typed client with only `fetch` stubbed
    - `Login.test.tsx`: redirect on `EMAIL_NOT_VERIFIED`, and no redirect for a 403 whose message mentions "verify" but has no code
  - **Live API check:** `live-check.ps1` (a scratchpad script, not committed) ran against the rebuilt local backend, using two synthetic `rolepages.*.20261110193618@upr.edu` accounts with codes read from Mailpit. The first moderator came from `APP_BOOTSTRAP_ADMIN_EMAIL`, which was set for one container restart and then removed. **All 30 checks passed**:
    - Unverified login returns 403 with `code: EMAIL_NOT_VERIFIED`.
    - Login and `/me` return `roles`.
    - A non-moderator gets 403 on the pending queue.
    - The pending queue returns all five paging fields.
    - `STUDENT` and `INSTITUTIONAL` without an organization are refused with 400.
    - Assigning `MODERATOR` returns 201 with the assignment; a duplicate returns 409.
    - The member's `/me` and access change in the same session after assign and after revoke.
    - Revoking one's own moderator role returns 400; revoking again returns 404.
    - The audit log holds `ROLE_ASSIGNED` and `ROLE_REVOKED` with the admin as actor and `USER` as target.
  - **Test client note:** the session cookie is `Secure`, and .NET Framework drops it over `http://`. The script re-adds it the way a browser does for `http://localhost`.
- **Run 3, 2026-11-11 UTC (2026-11-10 Puerto Rico):** `main` at `309ffa9` (PR #127 merged) merged into the branch.
  - **Merge:** only additive conflicts, in `development-log.md`, `test-evidence.md` and the two generated API files. The generated files were then regenerated from the rebuilt backend; the result matches main's apart from the server URL. OpenAPI 3.1.0, 16 paths.
  - **Migration (per Gabriel's PR #127 handover):**
    - **API layer:** `contracts.ts` deleted; `roleData.ts` uses generated `components['schemas']` types and the typed client. The feed sends only the approved filters: `category`, `keyword`, `sourceLabel`, `organizationId`, `deadlineOnOrBefore`, plus `page`/`size`. It never sends `field` or the deprecated `type`.
    - **Student feed:** the six approved categories, with no `Event`. `sourceLabel` is shown apart from `source`. Dates are formatted in `America/Puerto_Rico`. Paging uses Previous/Next, since the feed returns a plain list.
    - **Company dashboard:** shows the persisted `approvalStatus` (Pending approval / Approved / Not approved) instead of a derived profile status. A pending owner gets a notice and the read-only view.
    - **Pending owners and the company area:** a pending owner has no `COMPANY` role, so the `/company` guard and nav now also admit `EXTERNAL_ORGANIZATION` accounts. The backend still answers 403 for any external account without an approved or pending membership.
    - **Office and company organization choice:** after a 409, the user enters an organization ID, which is kept in `?organizationId=`. The frontend never picks one, rejects malformed IDs before calling the API, and shows the 403 message for an organization the user doesn't belong to.
    - **Errors:** 401 now shows "Your session has ended" with a sign-in link.
    - **Unchanged:** the moderator pages keep their current endpoints, and "Reported listings" stays "not available" until reporting (#37) has a write workflow. Save, View details, Create, Post, Manage/Edit and Review stay disabled with the issue that builds them.
  - **Frontend checks:** typecheck, lint and build exited 0. **`npx vitest run`: 20 files and 177 tests passed.**
    - Tests added for: the approved filter set and query, the category and publisher lists, organization-ID validation, empty feeds with and without filters, paging, 401, `approvalStatus` (pending and rejected), the 409 picker, an address-bar organization, a malformed ID, and the external-account guard.
    - `roleData.test.ts` now runs the real typed client with only `fetch` stubbed.
    - Prettier with `--end-of-line auto` passed. The unmodified `npm run format:check` reported 66 files, all because of Windows CRLF working-tree line endings (see TE-12); Linux CI is authoritative.
  - **Real-browser check:** headless Google Chrome via `playwright-core` 1.49.1, installed in a scratchpad and not added to the project, ran `ui122-browser.mjs` (scratchpad, not committed). It drove Vite (`VITE_API_TARGET=http://localhost:18090`) against a disposable Compose project, `colegio-ui-122`, on alternate ports, built from the merged code (Flyway V1–V8).
    - **Seed:** seven synthetic `ui122.*` accounts were registered and verified through the API. Roles, four organizations, a capstone team, six listings (including the `2026-11-21T03:59:59Z` / `04:00:00Z` boundary pair), a save, two responses and a report were inserted with SQL into that disposable database only. Registration accepts only `@upr.edu`, so the company and pending-owner accounts were switched to `EXTERNAL_ORGANIZATION` with `example.test` emails by SQL.
    - **First result: 45 passed, 1 failed.** At 375px, an administrator's header nav (five links on one non-wrapping row) made the page 448px wide. The fix lets the nav wrap. Two script-side selector and timing fixes followed.
    - **Final: 46/46 passed on two consecutive runs:**
      - **Student feed:** shows the five eligible listings and no draft, with source labels kept apart. Each filter returns the expected rows: category, publisher, organization and keyword. Deadline `2026-11-20` keeps `03:59:59Z` and drops `04:00:00Z`. A partial organization ID is refused with focus on the field, and the filtered empty state appears.
      - **Student activity:** 2 active responses and 1 saved.
      - **Office:** tiles show 2/1/1, and the backend picked the user's only office. With two offices, the picker appears and validates input; it leads to an empty department and then to a populated office. A foreign organization shows 403.
      - **Company:** tiles 2/1/Approved. The pending owner reaches the read-only dashboard from Dashboard and sees Pending approval, with posting disabled.
      - **Moderator:** the queue lists the pending company. Assigning `MODERATOR` to the student lets the student's open session reach moderation on its next load. After revoking with confirmation, the student's next request shows the 403 message. The audit log shows both events.
      - **Access:** a student is sent from `/institution` to `/forbidden`, and an anonymous visitor to `/login`. Clearing cookies mid-session shows the 401 message.
      - **Keyboard and accessibility:** Tab reaches the sidebar with a solid focus outline, and Enter opens the section. **axe-core in Chrome with colour contrast enabled** (WCAG 2 A/AA, 2.1 AA, best practice) found no violations on the student, office, picker, company, pending-company, review-queue and accounts pages.
      - **Layout:** no horizontal scroll at 375px on the student, office, company and audit-log pages.
    - **Disposable stack:** the `colegio-ui-122` stack is not the developer stack and was removed after the run.
- **Expected:**
  - For each page: content, loading, empty, retryable error and 403 states.
  - `scope="col"` headers; unbuilt actions disabled, with their accessible description naming the issue that builds them.
  - The current sidebar section marked; keyboard-only section navigation; no axe violations.
  - Role guards admit the matching role and the administrator, and send other roles to `/forbidden` and anonymous visitors to `/login`.
  - The live check returns the statuses, messages and shapes the admin pages rely on.
- **Actual:** as listed for each run above. jsdom prints `HTMLCanvasElement's getContext() … not implemented` during axe runs; it is a warning only, and those tests pass.
- **Source:** [Issue #122](https://github.com/1uismar33r0/Colegio_Connect/issues/122), PRs [#124](https://github.com/1uismar33r0/Colegio_Connect/pull/124), [#125](https://github.com/1uismar33r0/Colegio_Connect/pull/125) and [#127](https://github.com/1uismar33r0/Colegio_Connect/pull/127), the commit containing this record, and the core wireframes on `Issue-13-Wireframes`.
- **Result:** **Pass** on this branch. Run 3 covers all four role areas on real backend data, through component tests and a real-browser check against a disposable synthetic backend.
- **Limitations:**
  - **No organization list (backend dependency):** no endpoint lists the organizations a user belongs to. The organization choice and the feed's organization filter take a typed organization ID, and Accounts needs a pasted ID for `INSTITUTIONAL`.
  - **No user search:** there is no user search by email, so Accounts looks users up by ID taken from the audit log.
  - **Roles that can't be assigned:** no API assigns `STUDENT` or `COMPANY`, and registration links no pending company owner (`company_application_owners`). The browser check created both with SQL in the disposable database.
  - **Write flows:** listing creation, saving, responses, reporting and moderation decisions have no write endpoints yet. Their buttons stay disabled.
  - **Browser coverage:** headless Chrome at 1280px and 375px. No screen reader, Firefox/Safari or touch device was tested.
  - **Seeding:** the browser seed bypasses the missing write flows with SQL, so it shows the reads work, not how the data gets created.
  - **No ADR:** admin = `MODERATOR` has no ADR on `main`; open PR #123 proposes one.
  - **Hosted CI and review:** both are pending. This does not accept I15 or any issue criterion by itself.

<a id="te-15"></a>

## TE-15 - Main-based role dashboard read API verification

- **Date / revisions:** 2026-11-10; `origin/main` base `18ae2bad8bff7213798249eadf293de3d11c7157` (merged #124 and #125); dashboard code `7bcc8015bfc0672d55897f575fd2588ce05b166c` on `gabriel/issue-122-role-dashboard-main`. Luis's frontend was first checked at `94fd9fa5c08fd64aa60d0545fda1e28e47979b47` and rechecked at latest fetched `origin/feat/issue-122-role-pages` `47f3420e4680a0a15bcc1f8e93a6d332ec0cad57`. The prior stacked PR #126 remains separate.
- **Environment:** Windows PowerShell, Temurin 25.0.5+8, Maven Wrapper, Spring Boot 4.1.2, Docker Desktop with isolated PostgreSQL 18.6 and Mailpit, Node 24.16.0. Only synthetic users, organizations, listings, saves, responses, and reports were used. The test shell cleared an inherited `DEBUG=release` setting before Maven; that setting made an unrelated captured-log assertion fail when Spring DEBUG request logging was enabled. A clean run with normal logging passed.
- **Backend procedure / actual:** `backend/.\mvnw.cmd clean verify` after reordering the new Flyway migrations to V6-V8. **114/114 tests passed**, zero failures, errors, or skips; Maven `BUILD SUCCESS`. Included six dashboard integration classes, OpenAPI assertions, authorization negative cases, and clean/upgrade migration checks. A non-clean rerun after migration renaming had stale classes under `target`; the clean run removed that generated output and passed.
- **Combined frontend procedure / actual:** In a disposable detached checkout, merge the dashboard commit with Luis's branch without committing. Resolve overlapping router and CSS additions while preserving main's #14 auth pages and Luis's #122 role routes. `npm.cmd ci`, `typecheck`, `lint`, `test`, and `build` passed; Vitest **129/129** across 17 files. `format:check` failed across 72 files, including unchanged baseline files, under local Windows line endings. A second disposable checkout combined the main-based backend with Luis's latest `47f3420` branch, with only a test-evidence documentation conflict. Generated OpenAPI again had 16 paths. Typecheck, lint, and build passed, and Vitest **157/157** across 20 files passed. React emitted duplicate-key warnings in Luis's new admin page tests; no test failed. Both combined checkouts are test-only; neither Luis's branch nor this backend PR incorporates their conflict resolution.
- **OpenAPI / HTTP procedure / actual:** Run isolated `docker compose --env-file .env.example -p colegio-dashboard-main-122 up -d --build` with alternate local ports. Fetch `/v3/api-docs` and generate TypeScript schema: OpenAPI 3.1.0, 16 paths, five requested route schemas, required DTO properties, and nullable legacy `ReviewQueueItem.receivedAt`. Seed only synthetic rows directly into that disposable database. `node http-smoke.mjs` passed: all five anonymous routes returned 401; student feed/activity and approved label filter returned populated data; unsupported `Event` returned 400; office/company counts matched seed; cross-organization IDs returned 403; pending owner saw only the read-only approval state; moderator queue counted one report and one pending company without report detail. The extended script also verified an empty feed, wrong-role 403 responses, an explicit null legacy review timestamp, multi-office 409 plus selected-office 200, same-session moderator revocation (queue 403 and `/api/auth/me` role removed), and same-session student suspension (feed 403). These changes were made only to the disposable synthetic database. The seed and smoke script are in the disposable combined checkout, not the PR.
- **Approved-schema follow-up (2026-11-10 local / 2026-11-11 UTC Cristian comments):** Cristian [approved the ownership, trust-label, dashboard and 18-case design](https://github.com/1uismar33r0/Colegio_Connect/pull/127#issuecomment-6783075535), then [specified Puerto Rico date semantics and temporary `type` compatibility](https://github.com/1uismar33r0/Colegio_Connect/pull/127#issuecomment-6783096064). The revised V6 adds `capstone_teams`, nullable exclusive `organization_id`/`capstone_team_id`, three checked trust labels and a student-project CAPSTONE rule; it removes `field` and `visibility`. V7/V8 continue to supply saved/response/report and pending-owner records. `CompanyStats.approvalStatus` now uses persisted organization status, and `PROFILE_VERIFICATION` was removed. The V1–V5 upgrade fixture inserts synthetic users, roles, organization and audit before migrating to V8 and asserts all survived. The clean PostgreSQL 18.6 Testcontainers run after the revised schema passed **112/112 tests**, no failures/errors/skips. The 18 expected-ID feed cases comprise six categories, three trust labels, two organizations, two Puerto Rico deadlines, two keywords and three combinations. Separate assertions cover `type` alias/same-value acceptance, conflict/unsupported Event/old field/invalid date 400, unauthorized/suspended access, hidden/rejected/expired/unapproved exclusion, ownership CHECK/FK failures, public field minimization, stable pagination, and the `03:59:59Z` included / `04:00:00Z` excluded November 10 boundary under UTC and Pacific/Honolulu server defaults. The test clock is fixed at `2026-11-09T00:00:00Z`. This verifies a backend read-filter matrix, not the full I2 indicator, write workflows, browser UI or measured performance. Final-head verification and integration results are recorded below after execution.
- **PR #127 approved-schema verification (2026-11-10 local):** Source commit `30c643c3022abdaf1bb632153fdd7a7d8f48ccc3` on `gabriel/issue-122-role-dashboard-main`; main base `18ae2bad8bff7213798249eadf293de3d11c7157`. After the final eligibility change, `backend/.\mvnw.cmd clean verify -q` passed **112/112**, zero failures/errors/skips. Fresh PostgreSQL 18.6 creation applied V1–V8; the upgrade test inserted users, role assignments, a pending organization and audit at V5, then applied V6–V8 and checked preservation. OpenAPI integration assertions covered five paths, required `sourceLabel`, `approvalStatus`, removed `PROFILE_VERIFICATION`/`profileStatus`, canonical filters, and deprecated `type`. A disposable merge of this commit with Luis's `47f3420e4680a0a15bcc1f8e93a6d332ec0cad57` resolved only documentation conflicts. `npm.cmd ci`, `api:fetch` from isolated backend `http://127.0.0.1:18083`, `api:gen`, `typecheck`, `lint`, `npx.cmd vitest run` (**157/157** in 20 files), and `build` all exited 0. Generated OpenAPI 3.1.0 had 16 paths. The generated schema exposes `sourceLabel`, `category`, deprecated `type`, `deadlineOnOrBefore`, and persisted `approvalStatus`; the review reason omits `PROFILE_VERIFICATION`. Luis's current handwritten DTOs and mocks let those checks pass despite runtime incompatibilities: `StudentDiscover` still sends removed `field` and offers `Event`, while `OrgDashboard` still reads `profileStatus`. These require Luis changes; his branch was not modified.
- **Isolated live HTTP (same date/revisions):** `docker compose --env-file .env.example -p colegio-dashboard-schema-127 up -d --build` in the disposable combined checkout, with PostgreSQL port 15434, Mailpit 11027/18027 and backend 18083. A first attempted Mailpit port 11026 was occupied; retry on 11027 succeeded. Synthetic seed inserted student, office, approved company, pending owner, moderator, team owner, five listings (including two UTC boundary instants), saves, responses and a report. `node http-smoke.mjs` passed: all five anonymous dashboard routes 401; student feed four rows and activity 1/1; all three source labels and public team name without contact data; `deadlineOnOrBefore=2026-11-10` included `2026-11-11T03:59:59Z` and excluded `04:00:00Z`; canonical CAPSTONE/source and compatible `type` alias returned expected team rows; conflicting alias, old `field`, invalid date and `Event` returned 400; office published/draft 1/1 and foreign-org 403; company active/responses 1/1 with `approvalStatus=APPROVED` and foreign-org 403; pending owner `PENDING` read-only; moderator two queue items, one report and one pending company check without reporter detail. Empty results, wrong-role 403, nullable legacy `receivedAt`, multi-office 409 then selected-office 200, same-session moderator revocation 403 and student suspension 403 also passed. The synthetic SQL and script remain in the disposable checkout, not in PR #127. These functional checks do not establish browser rendering, complete frontend integration, I2 acceptance, latency, or load performance.
- **Result / limits:** **Pass** for branch-local backend functional checks and isolated HTTP smoke. This does not measure latency or load, establish browser layout/accessibility, exercise user-facing write workflows, or accept proposal indicators. The pending-owner link is not yet populated by registration. Luis's latest moderator page uses main's existing pending-company endpoint and no longer consumes `ReviewQueueItem.receivedAt`; any future switch to the combined queue must handle its nullable legacy date. His student `Event` filter still has no approved backend category and returns 400. Student, office, and company pages still use handwritten DTOs and mock `roleData`; their green component tests do not establish live browser compatibility. Hosted [CI run 42926166554](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/42926166554) passed Backend, Frontend, Container, and CI Gate at PR #127 head `bb523edb991ee844d8ca2706a1066bfd8f4821e5`. Cristian's review remains pending; any later documentation-only head needs its own CI result.

<a id="ci-triggers"></a>

### Issue #2 unrestricted push and PR trigger verification

- **Date / SHA:** 2026-11-07 UTC; historical branch checkpoint `6852a0cecf297284eecb3c3439ea27d91fb90cf2`, containing trigger implementation commit `242046d`. PR #106 later merged as `a128824`; ready-for-review PR #107 targets `main` without rewriting its branch history. Latest recorded verified checkpoint: `678c43e610c906621a821c679aa1345204686b84`.
- **Environment:** GitHub-hosted `ubuntu-latest`; Temurin Java 25, Node 24, Maven wrapper, npm locked dependencies, Docker/Compose. Local supplementary checks used Windows PowerShell, Node 24, and Docker Compose static parsing; local Java 17, unavailable Docker daemon, and absent `actionlint` prevented equivalent full local execution.
- **Procedure:** push `gabriel/issue-2-ci-trigger-coverage` to exercise unrestricted `push`; open stacked draft PR #107 targeting `Issue#13-frontend-setup` to exercise unrestricted `pull_request`; inspect exact head SHA, event, jobs, steps, conclusions, and test summaries. Statically assert 15 trigger/job/gate/permission/concurrency lines and check documentation links, changed-path scope, whitespace, and credential patterns.
- **Expected:** both events start CI at the branch checkpoint; Backend, Frontend, Container, and CI Gate succeed; gate depends on every required job. No application source changes or main-only artifact upload occur.
- **Actual:** Historical [push run 42319237423](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/42319237423) and [PR run 42319380659](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/42319380659) passed at `6852a0c`. After PR #106 merged and PR #107 targeted `main`, [push run 42325561434](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/42325561434) and [PR run 42325565946](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/42325565946) each completed successfully at `678c43e`. The current PR run reports Maven **19 tests, 0 failures, 0 errors, 0 skipped** and Vitest **22 tests in 5 files**, plus successful lint, format, typecheck, generated-type drift check, production build, Compose validation, image build, and CI Gate. Main-only image save/upload correctly skipped for the feature push and PR. Static checks passed 15/15 and found no scoped-link, whitespace, unexpected-path, or credential-pattern failure.
- **Source:** ready-for-review [PR #107](https://github.com/1uismar33r0/Colegio_Connect/pull/107), the two linked runs, and [Gabriel's CI record](../gabriel/ci-cd/issue-2-ci-trigger-coverage.md).
- **Result:** **Pass** for Issue #2 AC1 at `main`-based checkpoint `678c43e`. **Limitations:** PR #107 still has no teammate review. Manual dispatch was configured but not invoked because AC1 requires push/PR, not manual execution. AC2 remains **Blocked**: no verified required-check enforcement or safe failing-merge rejection exists, and Gabriel lacks repository admin permission. These jobs do not constitute the 20 deployed scenarios or complete I13 acceptance.

<a id="frontend-compose"></a>

### Frontend Compose configuration checkpoint

- **Date / SHA:** 2026-11-06; synchronized base `e5cc181b3ebcf7b5cb1050547c1d82922068c064`; infrastructure commit `39a8527102a709dcd1e943a98a90337782f3a19a` on `gabriel/issue-3-frontend-compose`.
- **Environment:** Windows PowerShell; Docker client/server 29.5.2; Docker Compose 5.1.3; npm 11.13.0. Isolated project `colegio-connect-frontend-compose-test` with frontend 15173, backend 18080, PostgreSQL 55432, Mailpit UI 18025, and SMTP 11025.
- **Procedure:** first require a missing `services.frontend` from the rendered Compose JSON and observe failure; add the Node 24 Dockerfile, `.dockerignore`, service, proxy target, and port variable; assert the rendered service model and unchanged existing services/volume; run frontend lint, tracked-source formatting, typecheck, unit tests, and compile; build the frontend image; run all four services with `up -d --build --wait`; request frontend, backend health, Mailpit, and CSRF endpoints; inspect service health and volume labels; remove only isolated containers/network without `--volumes` and compare unrelated resources.
- **Expected:** Compose retains backend, PostgreSQL, Mailpit, and `postgres_data`; frontend uses Node 24, locked npm installation, port 5173, loopback host binding, a healthy backend dependency, and `VITE_API_TARGET=http://backend:8080`; frontend checks pass.
- **Actual:** missing-service check failed as expected before implementation. The rendered-model assertions passed afterward. ESLint and typecheck passed; 5 test files and 22 tests passed in 2.79 seconds; Vite transformed 116 modules and reported a 244 ms production compile. The standard full-tree format command failed because the Windows checkout has CRLF working-tree files and a local ignored test artifact; an equivalent tracked-source check using automatic line-ending handling passed. No React or Spring source was changed.
- **Runtime result:** initial automated Docker Desktop launch failed, then the user opened Docker Desktop and client/server 29.5.2 became available. Frontend image build passed in 49.988 seconds. The full `up --build --wait` command passed in 31.363 seconds, including backend build and health waits. Frontend returned HTTP 200 in 138.348 ms; backend health returned HTTP 200 with `UP` in 10.969 ms; Mailpit returned HTTP 200. Direct and Vite-proxied `/api/auth/csrf` both returned HTTP 204, and the proxy response produced one CSRF cookie. Backend, PostgreSQL, and Mailpit were healthy; frontend was running. A final cached-image `up --no-build --wait` rerun reached the wait condition in 12.646 seconds and repeated the HTTP, proxy, health, isolation, and cleanup assertions. npm reported 11 moderate dependency vulnerabilities during locked installation.
- **Safety result:** the isolated volume `colegio-connect-frontend-compose-test_postgres_data` differed from `colegio-connect_postgres_data`. Cleanup removed four isolated containers and their network without `--volumes`; zero of eight unrelated containers disappeared, and all 11 volumes remained, including both database volumes.
- **Source:** [frontend Compose record](../gabriel/infrastructure/frontend-compose.md), branch commit `39a8527`, [PR #113](https://github.com/1uismar33r0/Colegio_Connect/pull/113), and initial PR CI [42333630640](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/42333630640).
- **Result:** **Pass** for static configuration, frontend regression checks, isolated image build, service startup/health, HTTP, API proxy, volume isolation, and the initial PR head's Backend, Container, Frontend, and CI Gate jobs. The 31.363-second result includes build work and is not a pure startup benchmark. This is branch evidence, not merged Issue #3 acceptance and not I13 or I16 acceptance.

<a id="postgres-recovery"></a>

## Isolated PostgreSQL restart and fresh-login recovery

- **Date / SHAs:** 2026-11-07; verified main baseline `e5cc181b3ebcf7b5cb1050547c1d82922068c064`; earlier measured script `1f2d5b1`; failure-path hardening `fcc633f`; finalized-script verification at branch revision `c259a70` on `gabriel/issue-44-recovery`.
- **Environment:** Windows, PowerShell 7.6.9, Docker client/server 29.5.2, Docker Compose 5.1.3, existing Compose definitions with PostgreSQL 18.6, Mailpit 1.31.5, and the Spring Boot backend. Fixed isolated project `colegio-connect-issue-44-recovery`, runtime-selected loopback ports, generated synthetic credentials, new named volume, 1,000 ms polling, 300 s ceiling.
- **Procedure:** validate resolved Compose configuration; refuse pre-existing matching resources; start PostgreSQL, Mailpit, and backend; register and verify one synthetic `@upr.edu` student through the real CSRF and Mailpit flow; perform fresh login plus `/api/auth/me`; capture a fixed stable-field row count and checksum through `psql`; for each of exactly three trials start one stopwatch before restarting only PostgreSQL, require a changed `pg_postmaster_start_time()`, record the first database query and fresh login from independent cookie sessions, require backend `UP`, and compare the original signature. Verify labels before removing only the isolated project and confirm all pre-existing containers and volumes remain.
- **Expected:** each trial recovers database query and functional backend login in less than 300 seconds; PostgreSQL start changes; health is `UP`; the same student is returned; record count and checksum equal the original baseline.
- **Actual:** the earlier baseline was 2 records with checksum `eae1891050f25773acc0cb30cb5bddae`. Its database/login measurements were 1.013/1.094 s, 0.954/1.029 s, and 0.981/1.057 s. The finalized-script run used new synthetic resources and a distinct 2-record baseline checksum `237fe030f4f5596c4b9e1c573042f188`; its database/login measurements were 1.025/1.105 s, 0.981/1.054 s, and 1.038/1.111 s. All six start times changed, health was `UP`, and each run's count/checksum matched. No isolated resource remained after either completed run; the four pre-existing `colegio-connect-dev` containers retained their IDs and stayed running, and its PostgreSQL volume remained. A pre-trial attempt before the earlier run stopped before Trial 1 when PowerShell did not replay a Secure session cookie over HTTP; cleanup succeeded, the probe was corrected, and no measured trial was replaced.
- **Source:** [rehearsal procedure and measurements](../gabriel/reliability/issue-44-recovery-rehearsal.md), [`scripts/gabriel/issue-44-recovery.ps1`](../../scripts/gabriel/issue-44-recovery.ps1), `LoginService.java`, `AuthController.java`, Issue #44, proposal O5/I16.
- **Result:** **Pass** for both three-trial local persistent-volume restart rehearsals, including the finalized PR script. **Limitations:** each run used one synthetic identity fixture; local Docker only; no host/storage failure, hosted service, backup, or empty-volume restore; teammate review pending. Manually forwarding the backend's Secure session cookie over local HTTP verifies backend authentication and session behavior, not real-browser Secure-cookie behavior. This is partial I16 evidence and does not close Issue #44.

<a id="te-16"></a>

## TE-16 — Render Free staging preparation (Issue #4)

- **Date/revisions:** 2026-11-10 local; approved `main` base `309ffa93b7403ae2269251374aeb73ad38e81b34`; isolated `gabriel/issue-4-render-staging` worktree. Final implementation SHA and hosted results remain pending.
- **Baseline environment/procedure:** Windows PowerShell, Temurin 25.0.5+8, Docker Desktop/PostgreSQL 18.6 Testcontainers, Node 24. `backend/.\mvnw.cmd clean verify -q` passed **112/112**. `npm.cmd ci`, typecheck, lint, `npx.cmd vitest run` (**67/67** in 10 files), and build exited 0. The inherited `DEBUG` variable was cleared for Maven, as in TE-15.
- **Route/gate TDD:** Focused `RenderStagingRoutesIntegrationTest` first failed both tests: anonymous `/` returned 401 instead of the SPA, and staging registration returned 201 instead of 503. After the new explicit browser-route handling and property-driven registration gate, the focused suite passed 2/2. The staging-profile follow-up includes status-only database readiness and passed **2/2** focused tests. A subsequent `backend/.\mvnw.cmd clean verify -q` passed **114/114** tests, zero failures/errors/skips, at the phase-one working tree. The test uses fake mail and synthetic account input; no real student data or inbox value is recorded.
- **Limit:** These tests do not establish a Render deployment, browser compatibility, safe remote email verification, Free memory viability, I3 performance or I16 recovery.

- **Container checkpoint (2026-11-10 local / 2026-11-11 UTC; phase-two working tree after `36f5d9e`):** `docker build --file Dockerfile.render --tag colegio-connect:render-staging-local .` succeeded twice; the local image size reported by `docker image inspect` was **146,037,677 bytes** on the first build. The app ran in an isolated Docker network with `--memory 512m --cpus 0.1`, PostgreSQL 18.6 in a separate `--memory 256m --cpus 0.1` container, synthetic credentials and no database port publication. First fresh-schema startup reported **130.895 seconds** in Spring's startup log. Flyway validated and applied **V1–V8**; direct `flyway_schema_history` query returned **8 rows, highest installed rank 8**. At idle after HTTP checks, Docker reported app **259.5 MiB / 512 MiB** and database **48.53 MiB / 256 MiB**; in-container `ps` reported Java **269m RSS** and Mailpit **22m RSS** (different accounting units/methods). These are single observations, not peak or load results. `netstat -lnt` showed Spring on container port 10000 and Mailpit only on `127.0.0.1:1025` and `127.0.0.1:8025`.
- **HTTP/dependency checkpoint:** `node infra/render/smoke.mjs http://127.0.0.1:18084` passed **19/19** local checks: eight SPA routes returned HTML, a built Vite asset returned 200, missing asset 404, four anonymous API paths 401, public API docs 404, health/readiness 200, missing CSRF 403, and CSRF-bearing registration 503 under the default disabled gate. The initial script incorrectly expected `application/json` and 200 for CSRF bootstrap; Spring actually returned vendor JSON and 204, so the script expectations were corrected and rerun. Stopping only the isolated database made readiness return **503** after its 10-second DB check; restarting the database restored **200** and the eight migration rows remained. `docker stop --time 20` shut down the temporary app gracefully and exited **143**; Spring logged Tomcat and Hikari shutdown. The first image logged an unused generated Spring development password; the staging profile was changed to exclude that auto-configuration and the rebuilt result is below. No public Render deployment, hosted HTTPS/browser result, load test, recovery indicator acceptance, or remote email verification is inferred.
- **Rebuilt local image and private mail checkpoint (same isolated pre-#128 working tree):** The second image build exited 0. With `APP_REGISTRATION_ENABLED=true` **only in a disposable loopback-published local app**, `node infra/render/synthetic-mail-smoke.mjs http://127.0.0.1:18084 colegio-render-staging-app` passed synthetic registration, private Mailpit capture, code submission, verified login, `/api/auth/me` session restoration, student denial of admin audit access, and resend response. The script did not print the generated code. The rebuilt log had **zero** generated-development-password warnings. Idle Docker usage after this flow was **255.7 MiB / 512 MiB** for the app. An app restart reported **120.395 seconds** Spring startup and the one synthetic `users` row remained in the separate database. This local override is not a safe public registration setting; remote testers still cannot obtain private Mailpit mail. Later results after merging #128 must be recorded separately.

- **Reconciled #128 checkpoint (2026-11-10 local / 2026-11-11 UTC; merged working tree at `cc2878b` plus smoke-script refinements):** Fetched approved `main` `f0c4efe133d60e4fcc714838ee5fb43c4e1b76ea` (PR #128) and merged it without conflicts into the isolated staging branch. The final source includes the current React role pages and the #127 dashboard API/schema. `npm.cmd ci`, `npm.cmd run typecheck`, `npm.cmd run lint`, `npx.cmd vitest run`, and `npm.cmd run build` exited 0; Vitest passed **177/177** in 20 files. The first Maven attempt used host Java 17 and failed at compiler `release 25 not supported`; a Java 25 run with inherited `DEBUG` still present reproduced one captured-log assertion failure. With Temurin **25.0.5+8** selected and `DEBUG` removed, `backend/.\mvnw.cmd clean verify -q` passed **114/114**, zero failures/errors/skips. These setup failures were not application regressions.
- **Final-image local run:** `docker build -f Dockerfile.render -t colegio-connect:render-staging-final-local .` exited 0; image ID `sha256:677bcffa37726e0c41135d6349865f72a2a22af90854e53977e87c3e182c0bec`, size **146,045,601 bytes**. In isolated PostgreSQL 18.6, a newly created empty `colegio_final` database received Flyway **V1–V8** (8/8 history rows). The web image ran at **512 MiB / 0.1 CPU** and Spring reported **129.893 seconds** startup. First ready Docker sample was **252.9 MiB / 512 MiB**; during the expanded HTTP run, in-container `ps` showed Java `273m` RSS and Mailpit `22m` RSS. `netstat` showed only Spring port 10000 publicly bound in the container; Mailpit HTTP/SMTP listened on `127.0.0.1:8025` and `127.0.0.1:1025`. No database or Mailpit port was published from this test app. `node infra/render/smoke.mjs http://127.0.0.1:18084` passed **24/24** local HTTP checks, including current student, institutional, company and moderator browser routes, asset 200, missing asset 404, anonymous API 401, CSRF-less POST 403, disabled registration/resend 503 and unknown-account verification 400. An initial HTTP attempt during Spring startup ended before a response; the same script passed after the startup log reported readiness.
- **Dependency, mail and browser checkpoint:** Stopping only the isolated PostgreSQL container changed `/actuator/health/readiness` to **503**; restarting it restored **200**, with all eight migration rows intact. Scratch-installed `playwright-core` 1.49.1 drove local headless Chrome against the explicit loopback URL; `node infra/render/browser-smoke.cjs http://127.0.0.1:18084` passed signed-out home loading and protected-route redirect. A second local final-image container with registration explicitly enabled, published only on host loopback, passed `node infra/render/synthetic-mail-smoke.mjs http://127.0.0.1:18085 colegio-render-staging-mailtest`: synthetic registration, private Mailpit capture, code submission, verified login, session restoration, role denial and resend response. A synthetic STUDENT role was added to that isolated database after verification; the authenticated Chrome check then passed login, refresh/session persistence, Student page and 375px viewport width. The first authenticated browser assertion expected a Student heading that the page does not use; it was corrected to the actual heading and rerun. These checks avoided the earlier Computer Use host, which stopped because it could not verify the Windows browser URL; no access restriction was bypassed. Render CLI online Blueprint validation returned **401 Unauthorized**; local YAML parse and Free-plan/schema/isolation assertions passed. Render account validation, hosted HTTPS, authenticated office/company/moderator browser checks and proposal I3/I16 acceptance remain missing. [Render's health-check documentation](https://render.com/docs/health-checks) currently allows 15 minutes for new instances to pass checks and requires each HTTP response within five seconds; the local 130-second startup falls inside that window but does not prove hosted reliability.

- **Portless Render URI regression (2026-11-10 local / 2026-11-11 UTC; deployed failure at `0f5dace8`, repaired working tree before fix commit):** Connected Render service `colegio-connect` showed repeated `update_failed` deploys at `0f5dace8` and the non-sensitive log `Private PostgreSQL URL has no host and port.` The available Colegio Free PostgreSQL instance was separate from PurpleGlass. Running the old local image with a synthetic `postgresql://` URL containing encoded userinfo and **no explicit port** reproduced the exact error with exit 1 before Java startup. The parser required a `:` in the host authority. After the focused fix, `docker build -f Dockerfile.render -t colegio-connect:render-url-test .` passed, and `node infra/render/test-database-url.mjs colegio-connect:render-url-test` passed **13/13** network-free synthetic URL cases: default/explicit ports, both PostgreSQL URI schemes, encoded special characters, raw `@` userinfo, bracketed IPv6, and malformed scheme/host/port/database rejection. No credential appeared in the test output. A new isolated app with a synthetic portless URI, PostgreSQL 18.6, 512 MiB and 0.1 CPU started in **140.699 seconds**, reached readiness **200**, and passed the existing **24/24** local HTTP checks. Docker reported **298.4 MiB / 512 MiB** after smoke. This proves the local parser and full image path, not the live Render environment values or hosted recovery. [APP-01](../bugs/bug-log.md#app-01--render-startup-rejects-a-portless-postgresql-url) records the incident.

- **Authorized hosted parser-fix deployment (2026-11-10 local / 2026-11-11 UTC):** After user authorization, a manually started deploy of commit `ef46f75567213e80a0b57199fa18f86f083efdac` on the existing `colegio-connect` Free service became **live** as `dep-dbpt991srm7s738qasd0` at 02:39:54 UTC. Connected logs showed Hikari adding a PostgreSQL connection and Flyway applying **V1–V8**; no repeat of the old parser error was found. Read-only external HTTPS requests returned `/` **200** HTML, `/login` **200** HTML, `/actuator/health/readiness` **200** JSON, and signed-out `/api/auth/me` **401**. `node infra/render/smoke.mjs https://colegio-connect.onrender.com` passed **24/24** hosted HTTP checks, including built asset delivery and disabled registration/resend. The script's prior fixed output label said “local”; the passed command targeted the actual HTTPS URL, and the label was corrected afterward. The service's Render health-check path is currently unset, so platform readiness gating is not proven by the explicit endpoint request. Hosted browser login, safe remote verification mail access, load capacity and I3/I16 acceptance remain unverified.
- **Registration error UX follow-up (same local date; branch working tree after hosted `ef46f75`):** A user screenshot showed the intentional 503 registration gate rendered as “Something went wrong on our side.” A focused new `Register.test.tsx` case first failed 1/8 against that generic text. The form now describes account creation as unavailable and directs existing verified users to sign-in without exposing server details. Focused rerun passed **8/8**; full frontend typecheck, lint, **178/178** Vitest tests across 20 files, and production build exited 0. This is a local UI change until its own commit is deployed; the backend registration gate remains unchanged.

- **Hosted email preparation (2026-11-10 local / 2026-11-11 UTC; branch working tree after `ef46f75`):** The user's Resend account Domains page showed **no domains**. The user chose a single-account sandbox trial; Resend's `onboarding@resend.dev` can deliver only to the Resend account address. Added an HTTPS `EmailSender` adapter, a server-side signup/resend allowlist, and fail-fast configuration for missing key/sender or sandbox sender without an allowlist. The focused `ResendEmailSenderTest` and `RegistrationAllowlistTest` passed **5/5** against a synthetic local HTTP server and mocked repositories, including no response-body/code exposure and no database access for disallowed addresses. `docker build -q -f Dockerfile.render -t colegio-connect:resend-staging .` passed after the final allowlist safeguard. The new UI's focused test passed **8/8**. A broad `mvn test` run inside a Java 25 container reported **117 run, 0 failures, 106 errors** because Testcontainers could not access a Docker daemon; this is an environment limit, not a passing suite. Automatic review rejected mounting the host Docker socket into that test container because it would give broad daemon control. Hosted Resend delivery, signup/verification/login, and role access remain unverified.

- **Hosted Resend and first-administrator checkpoint (2026-11-10 local / 2026-11-11 UTC):** `gabriel/issue-4-render-staging` commit `3852e2a00874b40e9479579f38b3a1f569b6b4a7` deployed to the existing Colegio Free service as `dep-dbptlgrrjlhs73b2njs0` with registration disabled. Hosted `infra/render/smoke.mjs` passed **24/24**. Updating only `APP_REGISTRATION_ENABLED=true` triggered deploy `dep-dbptngrrjlhs73b2tot0`, which became live at 03:09:46 UTC. The same smoke passed **24/24**: registration/resend for a synthetic address outside the configured allowlist returned 503, while readiness returned 200; its old printed label '(disabled)' describes the earlier gate and is inaccurate for this allowlist result. Connected logs recorded one `ResendEmailSender` delivery SUCCESS, and the user confirmed receiving the code, verifying, and signing in. With the user's request for administrator access, the existing first-moderator bootstrap was configured for that verified account; configuration deploy `dep-dbptq3brjlhs73b35nmg` became live at 03:15:35 UTC, and its startup log explicitly reported 'moderator role granted to the configured account.' The user confirmed moderator access in the browser. No email address, password, code or API key is recorded here. This is one-account functional evidence, not general deliverability, performance, recovery, or final role-authorization acceptance.
<a id="te-25"></a>

## TE-25 - Issue #21 listing detail and named I2 search cases

- **Date / revisions:** 2026-12-11 (Puerto Rico). Base `origin/main` `0397d98`; code commit `fea4ee49542988c401906e56d96bea79b41e6262` on local branch `feat/issue-21-discovery-detail` (not pushed; no PR).
- **Environment:** Windows 11 with no host JDK. Backend runs used the `eclipse-temurin:25-jdk` container (Temurin 25.0.5.1+2) and the Maven Wrapper, copied from the worktree with the wrapper's CRLF stripped. Testcontainers ran PostgreSQL 18.6 through the mounted Docker Desktop 29.9.2 socket. Frontend checks used Node 24.16.0 and Vitest 5.1. All data was synthetic.
- **Focused procedure / actual:** `./mvnw test -Dtest=DiscoveryFeedIntegrationTest,DashboardOpenApiIntegrationTest` gave **29/29 passed**. The feed class has 28 tests: the 18 named cases `TC-21-AC1-01`–`18` from the [frozen catalog](discovery-search-cases.md), each checking exact ordered IDs and a `size=1` page-by-page sequence; the catalog-uniqueness check; the distractor exclusion check; the Puerto Rico boundary under two server time zones; and feed `deadline`. Detail tests check that detail equals its feed row for all seven listings with public-only fields, the category and public owner (null for the team), 404 for all nine distractors and an unknown ID with no listing text in the body, 400 for a malformed ID, 401 anonymous, 403 suspended, and 404 after the company's approval changes. The OpenAPI test asserts the detail path, the `ListingDetail` properties and required list, and `FeedItem.deadline`.
- **Mutation check:** with the `status = 'PUBLISHED'` rule temporarily removed, the same class failed **21 of 28** tests. Of the 18 named I2 cases, 10 failed with wrong ID lists and 5 more with server errors (the unpublished draft row has no posting time). Six other feed and detail tests also failed. The source was restored before any further run or commit.
- **Full procedure / actual:** `./mvnw verify` gave **137/137 tests passed**, no failures, errors or skips; `BUILD SUCCESS`, jar built.
- **OpenAPI / HTTP:** `docker compose --env-file .env.example -p cc-issue21 up -d --build --wait` from the worktree, with backend port 18091, PostgreSQL 15491 and Mailpit 11091/18092. All three services were healthy. `npm run api:fetch` saved OpenAPI 3.1.0 with **17 paths** (previously 16) and `api:gen` regenerated `schema.d.ts`. Anonymous `GET /api/listings/{id}/details` and `/api/listings/feed` both returned 401.
- **Frontend procedure / actual:** after adding `deadline` to the two mock feed fixtures: `typecheck`, `lint` and `build` exited 0, and `npm test` passed **177/177** in 20 files. `format:check` reported 81 files on Windows. Every file in the repository has CRLF line endings in this checkout (`core.autocrlf=true`). `prettier --check --end-of-line crlf .` passed, so the files differ only in line endings, and the LF content that CI checks is unaffected.
- **Result / limits:** **Pass** for the stated backend functional checks and contract regeneration. Hosted CI has not run, because the branch is local only by request. Team review is pending. No latency or load result exists for `TC-21-AC2` (I3). The surefire XML names the parameterized cases `[1]`–`[18]` in catalog order rather than by ID.
- **Reconciliation with updated main (same day):** `origin/main` moved to `7f5a79e`, which merges the #140/#141/#142 stack through `integration/dec11-combined-review`. That stack brings its own `GET /api/listings/{id}/details` (a `Detail` record with `category_detail` from V15), `isDiscoverable()`, MICROS-truncated clock comparisons, and Jackson 3 in tests. `git merge-tree` showed content conflicts in the feed service and test, the generated OpenAPI/schema, and three docs. Git merged the controller without a conflict, but the result had **two handlers on the same path**, which would fail Spring startup, so the textual merge could not be trusted. The merge commit resolves this with:
  - one `/details` handler returning `ListingDetail`, now with nullable `categoryDetail` so every field of the old `Detail` record keeps its name and type;
  - the service method kept as `details()` (used by `CompanyPublishingIntegrationTest`);
  - `isDiscoverable()` and MICROS truncation kept for all queries;
  - the feed test moved to Jackson 3, plus a `categoryDetail` assertion;
  - an OpenAPI assertion that the old `Detail` schema is gone;
  - a `deadline` on main's third mock feed fixture.

  This record was renumbered from TE-16 because main already uses TE-16–TE-24. After the merge, `./mvnw verify` passed **275/275** with `BUILD SUCCESS`; the logged constraint errors come from main's intentional failure-injection tests. The rebuilt isolated stack served OpenAPI 3.1.0 with **32 paths**. The regenerated schema differs from main only by `Detail` → `ListingDetail` and `FeedItem.deadline`. Anonymous detail returned 401. Frontend `typecheck`, `lint`, CRLF-tolerant Prettier and `build` exited 0, and `npm test` passed **188/188** in 20 files, including main's Discover tests that read `/details`.

<a id="te-26"></a>

## TE-26 - Issue #22 discovery UI: URL state, deadlines and detail states

- **Date / revisions:** 2026-12-11 (Puerto Rico). Local branch `feat/issue-22-discovery-ui`, based on the #21 merge commit `5ecc8c7` (which includes `origin/main` `7f5a79e`). Not pushed; no PR.
- **Environment:** Windows 11, Node 24.16.0, Vitest 5.1 with jsdom and axe-core. The page code calls the generated OpenAPI client; tests replace `roleData` with the synthetic mock in `src/test/mockApi.ts`.
- **Procedure:** from `frontend/`, ran `npm run typecheck`, `npm run lint`, `npx vitest run`, `npm run build` and `npx prettier --check --end-of-line crlf .`.
- **Actual:** typecheck, lint, build and the CRLF-tolerant Prettier check exited 0. Vitest passed **202/202** in 22 files: the 188 earlier tests plus 14 new ones.
- **New tests in `discoverQuery.test.ts` (3):** every filter and the page round-trip through the URL. Values the backend would reject are dropped instead of failing the page: an unknown category or source, an impossible date, a non-UUID organization, a keyword over 100 characters, and a page outside 1–10000.
- **New tests in `StudentDiscover.url.test.tsx` (11):**
  - a deep link loads its filters and page into both the API call and the fields;
  - hand-edited invalid parameters are ignored;
  - Apply writes the URL, and browser Back restores both the earlier query and the field values;
  - a new search resets the page;
  - keyboard focus stays on Apply filters;
  - the `role="status"` count reads "Showing 3 opportunities." or "No opportunities found.";
  - each card shows "Closes Jun 14, 2027" in a `<time datetime>`;
  - the details toggle names its region with `aria-controls`;
  - a 404 from `/details` shows "This opportunity is no longer available…" without a retry button;
  - other errors offer Try again;
  - axe finds no violations with one card expanded and another in the 404 state.
- **Result / limits:** **Pass** at component level. jsdom computes no layout, so these axe runs cannot check color contrast or the real browser focus order. That browser-level evidence belongs to #28. Hosted CI has not run, because the branch is local only. Team review is pending.

<a id="te-27"></a>

## TE-27 - Issue #28 axe-core in Playwright and keyboard flows (I15 baseline)

- **Date / revisions:** 2026-12-11 (Puerto Rico). Working tree of local branch `feat/issue-22-discovery-ui` after `9d1b27e` (the #22 commit); the #28 commit follows on the same branch. Not pushed; no PR.
- **Environment:**
  - Windows 11, Node 24.16.0.
  - `@playwright/test` 1.66.0 with Playwright's Chromium (Desktop Chrome device profile, `America/Puerto_Rico` time zone).
  - `@axe-core/playwright` 4.14.1 and axe-core 4.14.1.
  - Vite dev server on port 5180, started by Playwright.
  - Every `/api` request answered by `frontend/e2e/mockBackend.ts` with synthetic data. No backend, database or real account was involved.
- **Procedure:** from `frontend/`, ran `npm run test:e2e`, plus `typecheck` (which now includes `tsconfig.e2e.json`), `lint`, `npx vitest run`, `build`, and `npx prettier --check --end-of-line crlf .`.
- **Axe scans:** 17 page states with rule tags `wcag2a`, `wcag2aa`, `wcag21a`, `wcag21aa` and `wcag22aa`, color contrast included:
  - home, sign in, create account, verify, not found;
  - Discover: default, filters from the URL, empty, load error, details open with Apply, detail 404, report dialog;
  - student responses and profile;
  - institution overview, company dashboard, moderation review queue.

  The test fails on any Critical or Serious finding and attaches all findings to the report. It also fails if a page requests an `/api` path the mock does not answer.
- **Keyboard flows (2):**
  1. Sign in from a protected page with Tab, typing and Enter. Search with typed keyword, arrow-key category and Enter on Apply, checking the URL, the announced count and that focus stays on Apply. Open details with Enter and close them with Space, checking that focus stays on the toggle. Open the report dialog, close it with Escape and check that focus returns to the opener, then submit a typed report. Check that Back restores the unfiltered feed. On every key step, check for a visible focus indicator.
  2. Enter on Next page, which announces page 2. Open More filters with Enter, type an invalid organization ID, and check that focus returns to the field with `aria-invalid`.
- **Actual:** **19/19 passed**, with no retries and none flaky. Axe found **0 violations of any impact** across all 17 states. `typecheck`, `lint`, `build` and the CRLF-tolerant Prettier check exited 0. Vitest still passes **202/202** in 22 files: the `e2e/` folder is outside Vitest's `src/**` include.
- **Mutation check:** two temporary regressions were made in committed, unmodified files, and those files were then restored with `git checkout`.
  - `.hint` color set to `#c8c8c8`: 16 of 17 scans failed with Serious `color-contrast`. The report-dialog scan passed, because the open modal makes the page behind it inert.
  - The Keyword `<label>` replaced by a `<span>`: axe did **not** flag it, because the input's placeholder still gives it an accessible name. The keyboard flow failed at `getByLabel('Keyword')`.

  So the gate catches contrast regressions, and label regressions need the keyboard tests as well.
- **Dependency audit:** `npm audit` reports 11 findings (10 moderate, 1 critical: `cross-spawn`, through the eslint/typescript-eslint chain). The counts are the same before and after adding the Playwright packages, so the new packages add none.
- **Result / limits:** **Pass** for the automated baseline. Not yet I15 acceptance:
  - The manual [keyboard checklist](accessibility/keyboard-checklist.md) has not been run.
  - Data is mocked, and pages the mock does not serve (company publishing, applicant detail, moderation decisions, restrictions) are not scanned.
  - Alt+Left is not mapped to history in headless Chromium, so that step calls `page.goBack()`.
  - CI does not run Playwright yet; wiring the job is coordinated with Gabriel.
  - Only Chromium was tested.

  The results are recorded in the [per-sprint log](accessibility/results-log.md).

## Hosted discovery release on Render

On December 11, 2026, Codex checked the hosted staging app at `b1231ac809f275fb1e4e6eff6eb4f4acf80eabce`. [Deployment and CI record](../deployment/render-staging.md#hosted-discovery-release-december-11-2026)

| Hosted check | Observed result |
| --- | --- |
| HTTPS readiness | HTTP 200, `UP`. |
| Direct navigation | Both `/listings` and `/moderation/organizations` served the SPA over HTTPS. A fresh Edge window in the moderator profile opened the Organizations URL and rendered the Colegio Connect sign-in page. |
| Released frontend | Both routes referenced `index-D_6MpdtA.js`. SHA-256 of the downloaded script and the rehearsed local artifact matched at `f42b2147a7d89efe17b662bedcbd3174fcf94a8217eae8d2aac8a4512b6fe1eb`. |
| Signed-out API boundary | Both `/api/auth/me` and `/api/admin/companies` returned HTTP 401. |
| Moderator oversight | After signing in, **Moderation → Organizations** displayed **Company oversight** and “No external companies are registered.” Refresh preserved the result. **Company** displayed the same oversight screen. |
| Moderator discovery | **Student → Discover** displayed the search form, **Open moderation queue**, and “There are no open opportunities right now.” Direct navigation to `/listings?keyword=hosted-demo&category=INTERNSHIP` selected Internship, filled in the keyword and displayed “No opportunities match these filters.” |
| Browser Back | From the filtered listings URL, the browser opened the review queue, which showed “Nothing is waiting for review.” Back restored the exact listings URL, the keyword and the Internship selection. |
| Company responses screen | Direct navigation to `/company/responses` under the moderator account returned company oversight and displayed no applicant information. There was no private synthetic application against which to verify record-level denial. |

The hosted rehearsal stopped before submission. No external companies were registered, discovery had no published opportunities, and only a moderator account was available. An approved synthetic company representative and a synthetic student able to submit two distinct applications are needed to verify posting, approval persistence, matching student and moderator listing details, profile-field selection, both contact decisions and denial on a populated private application. The requested populated oversight and published student screenshots could not be captured on this deployment. Earlier screenshots and populated browser checks used disposable local fixtures.

### Presentation account fixture verification

Gabriel selected a staging-only fixture because a single registration recipient cannot create the two separate accounts. Codex verified the fixture locally with PostgreSQL 18.6 and the release migrations through V17. All four database checks passed, covering account types and login hashes, role and pending ownership, repeat execution, an identity collision, password separation and rollback after a late ownership-insert failure.

A separate disposable database was migrated by the Java 25 release backend. Through its real HTTP API, both synthetic accounts signed in. The student could open the application profile. The pending representative had no roles and received 403 on the student profile. A disposable moderator approved the company with HTTP 204. At the next sign-in the representative had the Company role. The moderator received 403 on the student applications endpoint. Codex performed these checks locally. The team has yet to run the fixture on Render, so there are no hosted fixture records, demo listings, application receipts or screenshots for these steps. The [operator procedure and presentation script](../deployment/render-staging.md#preparing-the-two-presentation-accounts) document the remaining hosted work.
