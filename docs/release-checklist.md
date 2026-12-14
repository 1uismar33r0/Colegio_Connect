# Colegio Connect demo and release checklist

December 13, 2026. Run the local candidate `integration/dec13-rc` with main `ef184c3` (including #158, #160 and #161). The default walkthrough uses RC publisher profiles. [TE-38](testing/test-evidence.md#te-38) identifies the builds and the journeys actually tested. **US15 stops at pending.** This is not a deployment procedure.

## Start a fresh local demo

Use a clean checkout, Docker Desktop with Linux containers and PowerShell 7. Run this command from the repository root.

```powershell
pwsh -NoProfile -File scripts/testing/demo.ps1
```

The [launcher](../scripts/testing/demo.ps1) builds the four services under a unique project with a new database and random database password. Leave ports 35173, 38080, 35432, 31025 and 38025 free. Keep the terminal open. Type `stop` at the prompt to remove this demo and its temporary data. Restarting the script creates a fresh dataset. No shared database or hosted email is used.

**On the RC without #163**, the launcher seeds one synthetic approved department. It adds no members. The moderator comes from verified first-user bootstrap. Company registration and approval stay separate.

**To rehearse US2 without a seed**, use Luis's [#163](https://github.com/1uismar33r0/Colegio_Connect/pull/163) checkout. The form fits the organization model on proposal page 14. From the RC root, with the other demo stopped, use a new worktree path.

```powershell
git fetch origin feat/office-organizations
git worktree add --detach ../office-demo 755b0c89d368ae7fbfe959106af3a151fde4c4b3
pwsh -NoProfile -File scripts/testing/demo.ps1 -ApplicationRoot ../office-demo
```

After US1, open **Moderation ? Organizations**, create **Demo department** with type **Department** and confirm zero members. Do US2 and verify one member and the creation event in **Audit log**. This [browser rehearsal](https://github.com/1uismar33r0/Colegio_Connect/pull/163#issuecomment-7686792971) used the PR before human approval. Use the ID from Organizations for US6 on this checkout. Publisher profile pages are RC-only.

## Demonstrate the 15 stories

Use separate browser profiles per actor or sign out before switching. Use only synthetic addresses, unique temporary passwords and the local [Mailpit inbox](http://localhost:38025). Avoid displaying codes, passwords or full mailboxes during the presentation. Register each account at [Create account](http://localhost:35173/register). Use deadlines at least ten days ahead.

| Story | Actions and observable result |
| --- | --- |
| US1 | Register `rcmoderator@upr.edu` as a UPRM member. Verify the code, then press Enter in the terminal. Wait for activation before signing in. Repeat registration and verification for `demooffice@upr.edu`, `student48@upr.edu` and `studentpeer@upr.edu`. Only the first account receives bootstrap privileges. |
| US2 | Moderator opens **Accounts**, searches for demooffice, selects **Manage**, assigns **University office or department** for **Demo department** and checks the audit log. Sign the publisher in again. Use a spare verified account to demonstrate granting and revoking Moderator. The directory is on main via #158. |
| US3 | Register `business@example.test` as a company with name and description. Verify and sign in. Show pending status and blocked publishing. |
| US4 | Moderator opens **Review queue**, reviews the company and approves it. Refresh the company dashboard. Check the audit event and local notification. To show rejection, use a separate company and enter a reason. |
| US5 | Office opens **My opportunities**, creates a job named **Island fieldwork**, supplies the required detail, saves, edits and submits. Show its verified label. Use a separate practice listing for moderation. The office supports six categories and the company four. |
| US6 | Student opens **Discover**, searches for Island, chooses Job and the institutional publisher, sets a later closing date and applies. Expand **More filters** for the organization ID from the office profile link. Open details and show the deadline. |
| US7 | Save the job, open **Saved opportunities**, revisit its details and remove it. Save again, close it as the publisher and refresh Saved to show that unavailable content is withheld. Renew before US8. |
| US8 | Student sets both fields in **Profile**, opens the job and applies with only Study area checked. Show the receipt in **My responses**. |
| US9 | Office opens **Responses** for its own job. Show only the selected field, request contact, then accept as the student. Show mutual contact and withdraw. This is an application introduction, separate from US15. |
| US10 | Report the practice listing with a synthetic reason. Show the item under **Moderation / Reports**. Use three distinct eligible reporters for automatic hiding, or demonstrate manual hiding with one report. |
| US11 | Review the report, hide if still published, confirm the decision, check disappearance and clear the hold. Show the audit events. To demonstrate suspension use a spare synthetic account under **Accounts**, confirm and test sign-in denial. Do not suspend a presenter. |
| US12 | As the approved company post **Sponsor call** in Capstone call. Submit and approve in the moderator queue. A student applies with only Study area selected. Inspect **Student responses** as the original poster. Contact remains absent until a separate request and acceptance. |
| US13 | Student48 opens **Capstone teams**, creates **Water lab**, invites studentpeer and drafts **River monitor** with **Equipment and mentorship** as support. The peer refreshes teams, enters alias Analyst and joins. Owner submits. Moderator approves before discovery. |
| US14 | Company opens **Find student projects**, selects River monitor and sends **Monthly equipment loans and mentoring** via **Express Interest**. Show **Sent interest**, both students' **Sponsorship requests** and two separate notifications. |
| US15 | **Incomplete.** Show PENDING and no released contact details. Stop here. The five [pairing cases](testing/sponsorship-consent.md) describe the missing decisions. There is no working team acceptance or decline endpoint. |

## Release gates

- [x] #156 through #161 landed. [Main CI](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/49205871962) passed with V20 through V22.
- [ ] Check final reviews and CI for [institutional creation](https://github.com/1uismar33r0/Colegio_Connect/pull/163) and [project privacy](https://github.com/1uismar33r0/Colegio_Connect/pull/164). Candidate profiles, headers and test scripts require their own integration review.
- [ ] Pair on [#52/#80](testing/sponsorship-consent.md). Record both human programmers, date, commits and a different teammate's security review. Agree recipients, fields, timing, withdrawal, retention and renewed consent. Each participant authorizes only their own fields. Test a second representative of the **same company** alongside a different company. Neither can impersonate the requester or inherit their consent. Verify disclosure only to expressly authorized individuals on every read.
- [ ] During pairing run the five pending contract tests with `./mvnw.cmd -Dtest=SponsorshipPairingContract test` in backend. Cover concurrent and stale decisions, current membership and role loss, approvals, suspension, rollback, single audit and post-commit notices. Prove zero contacts on decline. Promote the tests, regenerate OpenAPI and types, rerun full CI and exercise registration through authorized release with real browsers.
- [ ] Confirm [deployment prerequisites](deployment.md), approved environment, TLS, private PostgreSQL credentials, Flyway upgrade, backup, restore and rollback. Check readiness, secure cookies and bootstrap removal. Keep public registration gated until a verified sender, `APP_MAIL_PROVIDER`, `APP_MAIL_FROM`, `RESEND_API_KEY` and HTTPS `APP_REGISTRATION_URL` are configured and actual verification, invitation and decision delivery is evidenced.
- [ ] Obtain explicit target, scope and window authorization before hosted security testing. Cover guest and signed-in roles, triage alerts, resolve High/Critical findings and complete ASVS L1. [Local passive results](testing/2026-12-13-acceptance.md) cover sanitized responses only.
- [ ] Rehearse the [22 local cases and I1-I17 gaps](testing/2026-12-13-acceptance.md) on the approved deployment, including both sponsorship directions, privacy, email, recovery, keyboard and axe. Run usability sessions with at least six representative participants and measure the 80% task-success target. Record failures, fixes and final acceptance before release.
