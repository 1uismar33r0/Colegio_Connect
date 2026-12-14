# Colegio Connect release checklist

December 13, 2026. Review branch `integration/dec13-rc` includes main `c4295fd` and the five [synchronized PR heads](testing/test-evidence.md#rc-dec13-sync) at `7d23ff7`. This is a local candidate through pending sponsorship interest. Do not deploy this branch.

Local launch checked on Windows with Docker Compose 5.1.3 at `02abc9c`. All four services ran, 22 migrations passed and 58 live OpenAPI paths matched after normalizing the server URL. Registration and Mailpit returned 200, CSRF returned 204 and anonymous identity returned 401. No hosted verification.

## Local demonstration

With Docker Desktop running, use PowerShell in a clean checkout of this branch. Keep the generated `.env` for the same database volume.

```powershell
if (!(Test-Path .env)) {
  $password = [guid]::NewGuid().ToString('N')
  (Get-Content .env.example) -replace '^POSTGRES_PASSWORD=.*',"POSTGRES_PASSWORD=$password" -replace '^POSTGRES_PORT=.*','POSTGRES_PORT=15432' -replace '^BACKEND_PORT=.*','BACKEND_PORT=18080' -replace '^FRONTEND_PORT=.*','FRONTEND_PORT=15173' -replace '^MAILPIT_SMTP_PORT=.*','MAILPIT_SMTP_PORT=11025' -replace '^MAILPIT_UI_PORT=.*','MAILPIT_UI_PORT=18025' -replace '^APP_BOOTSTRAP_ADMIN_EMAIL=.*','APP_BOOTSTRAP_ADMIN_EMAIL=rcmoderator@upr.edu' | Set-Content .env -Encoding ascii
}
docker compose -p cc-rc-dec13 up --build -d --wait
```

1. Open [registration](http://localhost:15173/register) and verify synthetic `rcmoderator@upr.edu` with [Mailpit](http://localhost:18025). Run `docker compose -p cc-rc-dec13 restart backend` after verification, then sign in again. Bootstrap only works before the first moderator exists.
2. Register separate synthetic students and a company in separate browser profiles. Approve the company under Moderation. Create a student team, invite a peer, publish a project through moderator review and send interest as the company. Check both pending receipts and individual Mailpit notices. No student contact should appear.
3. To demonstrate office publishing on the empty local database, create one fixture office with the command below. Grant a verified student the institutional role for that office under Moderation / Accounts. Stop with `docker compose -p cc-rc-dec13 down` to retain the database.

```powershell
"INSERT INTO organizations (name,org_type,approval_status) SELECT 'RC office','UPRM_DEPARTMENT','APPROVED' WHERE NOT EXISTS (SELECT 1 FROM organizations WHERE name='RC office');" | docker compose -p cc-rc-dec13 exec -T postgres psql -X -v ON_ERROR_STOP=1 -U colegio_connect -d colegio_connect
```

## Release gates

- [ ] Obtain teammate approval and passing CI on each final head. Resolve #156 changes requested. After #157 lands, integrate only the expanded #35/#71 tests and associated evidence from the RC. #153 merged the four original cases. Check the endpoint inventory against the landed API and run the expanded suite in CI. Land #158 before retargeting #160 to main. Review #159 independently. Review candidate-only profiles, header fixes and rehearsal changes separately from #52. Preserve V20, V21 and V22 in order.
- [ ] Pair on [#52/#80](testing/sponsorship-consent.md). Record both human programmers, date, commits and a different teammate's security review. Agree recipients, fields, timing, withdrawal, retention and renewed consent. Each participant authorizes only their own fields. Test a second representative of the **same company** alongside a different company. Neither can impersonate the requester or inherit their consent. Verify disclosure only to expressly authorized individuals on every read.
- [ ] During pairing run the five pending contract tests with `./mvnw.cmd -Dtest=SponsorshipPairingContract test` in backend. Cover concurrent and stale decisions, current membership and role loss, approvals, suspension, rollback, single audit and post-commit notices. Prove zero contacts on decline. Promote the tests, regenerate OpenAPI and types, rerun full CI and exercise registration through authorized release with real browsers.
- [ ] Confirm [deployment prerequisites](deployment.md), approved environment, TLS, private PostgreSQL credentials, Flyway upgrade, backup, restore and rollback. Check readiness, secure cookies and bootstrap removal. Keep public registration gated until a verified sender, `APP_MAIL_PROVIDER`, `APP_MAIL_FROM`, `RESEND_API_KEY` and HTTPS `APP_REGISTRATION_URL` are configured and actual verification, invitation and decision delivery is evidenced.
- [ ] Obtain explicit target, scope and window authorization before hosted security testing. Cover guest and signed-in roles, triage alerts, resolve High/Critical findings and complete ASVS L1. [Local passive results](testing/2026-12-13-acceptance.md) cover sanitized responses only.
- [ ] Rehearse the [22 local cases and I1-I17 gaps](testing/2026-12-13-acceptance.md) on the approved deployment, including both sponsorship directions, privacy, email, recovery, keyboard and axe. Run usability sessions with at least six representative participants and measure the 80% task-success target. Record failures, fixes and final acceptance before release.
