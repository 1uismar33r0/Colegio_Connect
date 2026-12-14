# Local acceptance rehearsal, December 13, 2026

**In progress** on `gabriel/26-54-local-verification`, based on combined `17626ba`. Proposal tables 4 and 18 set the targets. The #54/#81 case selection awaits review by Luis and the team. All 22 local cases passed. The cases share one disposable fixture and stop on first failure. They use live Playwright UI and HTTP calls, including API-assisted setup, with no route mocks.

## Run and scope

Windows, Java 25, Node 24, Chromium, PostgreSQL 18.6 and Mailpit 1.31.5. Run Maven `verify` in backend, then `npm ci`, `npm run build` and `npx playwright install chromium` in frontend. From the root run `pwsh -NoProfile -File scripts/testing/sponsorship-chrome.ps1 -Passive`. [Workflow](../../.github/workflows/local-acceptance.yml) runs Friday or manually for sprint end once integrated. It takes no deployment target. YAML and action pins checked locally. The Actions job itself has not run.

## Scenario results

[Browser driver](../../scripts/testing/sponsorship-chrome.mjs) and [additional cases](../../scripts/testing/acceptance.mjs) at `2605d44`. Each category below repeats the publish, filter, open, save, revisit and remove sequence. Office publishing uses authenticated HTTP. The student opens details and uses Enter to save and remove in Chromium.

| Case | Check | Indicators | Local result |
| --- | --- | --- | --- |
| 01-06 | One each for job, internship, co-op, research position, research participation and capstone | I1, I2, I4, I7 | Pass, 6/6 |
| 07 | Register, verify by email, sign in and open student dashboard | I5, I12 | Pass |
| 08 | Create team, withdraw and renew invitation, join as read-only member | I6, I11 | Pass |
| 09 | Reject private contact, edit support request and submit project | I7, I11 | Pass |
| 10 | Moderator approves, company finds previously unavailable student project | I8, I11 | Pass |
| 11 | Three reports, auto-hide, deny detail, clear and verify audit without an office | I8, I9 | Pass |
| 12 | Office profile links to scoped responses | I6, I7 | Pass |
| 13 | Company profile links to scoped sent history | I6, I7 | Pass |
| 14 | Express interest once, reject duplicate and inspect pending receipt | I6, I11 | Pass |
| 15 | Both student receipts, individual notices and contact allowlists | I7, I11, I12 | Pass |
| 16 | Deny unrelated, suspended and revoked users, redact hidden project | I6, I7 | Pass |
| 17 | Remove teammate, close project, deny new interest and redact history | I6, I7 | Pass |
| 18 | Company capstone call, approval and application with one selected field | I7, I10 | Pass |
| 19 | Existing application contact request, mutual introduction and withdrawal | I7, I10 | Pass |
| 20 | Directory, student restoration and office/moderator grants and revocations in existing sessions | I6, I8 | Pass |
| 21-22 | Register and verify two companies, approve one, reject one, check UI, audit and mail | I8, I12 | Pass, 2/2 |

## Indicator checks and gaps

- **I2, I5-I8**. At `9e3a858` Maven verified 326/326 default tests including the [frozen 18-case matrix](discovery-search-cases.md), registration, login limits, authorization, privacy, audit and rollback. Playwright adds 18 matching and 12 exclusion checks. No claim of complete decision authorization or audit coverage.
- **I3**. [Local k6 result and 64 resource samples](../results/2026-12-13-discovery.json) at `9e3a858` via `python load-tests/run.py`. After 30 seconds of warmup, 25 users made 11,750 measured requests in 120 seconds against 5,000 listings. p95 was 7.015 ms with zero errors and zero 5xx.
- **I11-I12**. Blocked at pending interest. [Five paired-session tests](sponsorship-consent.md) remain outstanding outside the default suite. TE-39 records four failures and one error. Human pairing, consent decisions, decision mail and independent security review remain open. Case 19 uses ordinary applications. Local Mailpit does not establish hosted delivery.
- **I13, I15, I16**. Frontend lint and 261/261 Vitest tests passed. Live OpenAPI matched 58 paths. No observed 5xx, uncaught browser exceptions or server ERROR entries. Eight automated checks at 390 px returned zero axe violations and no horizontal overflow. Restart to health took 4.80 seconds with unchanged public-table row counts and content digests on the same database. Full manual keyboard testing, deployed execution and required CI remain unexecuted.
- **I17**. Not run. Six representative participants and measured task success are still required.

## I14 and #26/#67

Offline ZAP 2.17.1 inspected 15 sanitized responses from signed-out and four signed-in contexts. [HAR import](../../scripts/testing/zap-passive.yaml) disables replay. The container has no network and starts after teardown. Cookie flags and public shell HTML are retained. Request secrets and API data are excluded. This checks response headers and shell content only.

| Rule | Initial finding | Retest and disposition |
| --- | --- | --- |
| 10038 | Medium, CSP missing from four HTML responses | Fixed in `9e3a858`. No repeat. Swagger UI excluded. |
| 10054 | Low, CSRF cookie lacked SameSite | Explicit Lax verified on the wire. No repeat. |
| 10010 | Low, readable CSRF cookie | Still reported. Intentional for [header echo](../../frontend/src/api/client.ts), pending security review. Session cookie separately verified Secure, HttpOnly and SameSite=Lax. |
| 10109 | Informational, modern web application | Expected React shell. |

Zero High or Critical alerts in this sample. Earlier reports missed controls, including a run that failed the new gate. With one JVM processor and import delays, two offline repeats and one fresh run reported the same cookie alert and four shell instances. The gate rejects missing controls, missing reports and High or unknown risk. Review remaining alerts by rule and affected response each sprint, record a fix or rationale, and rerun. No active or hosted scan was performed. Deployed authenticated coverage, sprint history and I14 acceptance remain open.
