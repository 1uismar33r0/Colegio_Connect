# Environment configuration

Docker Compose provides the shared Vite frontend, Spring Boot backend, PostgreSQL 18, and Mailpit development environment. Copy `.env.example` to the ignored `.env` file and replace the sample database password before starting it. Never commit `.env`.

## Account invitations

Compose sets `APP_REGISTRATION_URL` to the local frontend registration page and captures email in Mailpit. For a standalone backend, set it to the trusted frontend URL ending in `/register`. Only HTTPS or local loopback HTTP is accepted. Missing or invalid configuration disables sending. Hosted delivery still requires an approved mail provider and verified sender.

## Team rules

- Keep real credentials and machine-specific values outside Git.
- Commit only example configuration with safe placeholders when an application needs it.
- Document each required setting, its purpose, and how to obtain a local development value before asking another team member to run the application.
- Use separate development values from any hosted environment values. Never reuse production credentials locally.
- If a secret is exposed in a commit or pull request, notify the team and rotate it; deleting the text from a later commit is not enough.

## Docker Compose variables

| Variable | Required | Purpose |
| --- | --- | --- |
| `POSTGRES_DB` | Yes | Local database name |
| `POSTGRES_USER` | Yes | Local database role |
| `POSTGRES_PASSWORD` | Yes | Local-only database password; replace the example value |
| `POSTGRES_PORT` | No | Host PostgreSQL port; defaults to `5432` |
| `BACKEND_PORT` | No | Host backend port; defaults to `8080` |
| `FRONTEND_PORT` | No | Host Vite development port; defaults to `5173` |
| `MAILPIT_SMTP_PORT` | No | Host SMTP port; defaults to `1025` |
| `MAILPIT_UI_PORT` | No | Host Mailpit UI port; defaults to `8025` |
| `APP_BOOTSTRAP_ADMIN_EMAIL` | No | Email of an already registered and verified `@upr.edu` account that becomes the first moderator at startup. Ignored once any moderator exists. |

Ports bind to `127.0.0.1` so development services are not exposed to the local network. PostgreSQL data is stored in the `postgres_data` named volume. PostgreSQL 18 uses `/var/lib/postgresql` as its persistent volume mount.

## Backend

- Java 25 is required.
- The API runs on port 8080 (Spring Boot default).
- In Docker, Compose supplies `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` to the backend.
- To run Spring Boot directly on the host, set those same variables. Use `jdbc:postgresql://localhost:5432/<POSTGRES_DB>` as the URL and reuse the local username and password from `.env`.
- Compose also supplies `SPRING_MAIL_HOST=mailpit` and `SPRING_MAIL_PORT=1025`. Outside Docker, the backend uses `localhost:1025` (Mailpit on the host).
- If local Windows SMTP sends stall during hostname lookup, start the host backend with `--spring.mail.properties[mail.smtp.localhost]=localhost` and `--spring.mail.properties[mail.host]=localhost` for Mailpit only.
- Flyway is enabled and applies the versioned migrations in `backend/src/main/resources/db/migration`. The merged identity baseline begins with `V1__identity_baseline.sql`; do not modify an applied migration. Add a new versioned migration for later schema changes.
- `app.mail.from` sets the sender address for emails (default `no-reply@colegioconnect.local`).
- `app.mail.provider` selects the email adapter. Local Compose defaults to `smtp` (Mailpit). Render staging can select `resend` for HTTPS delivery with `APP_MAIL_PROVIDER=resend`, `APP_MAIL_FROM` on a verified domain, and `RESEND_API_KEY` stored only in Render. Missing key or sender prevents startup. `fake` exists only in test sources (`src/test/.../FakeEmailSender`) and must never be used for a deployed app.
- Verification emails are sent after the registration or resend transaction commits (`VerificationEmailListener`). If delivery fails, the request still succeeds, an `Email delivery FAILURE` line is logged with a masked address, and the user recovers with **Resend code** after the 60 second cooldown. There is no automatic retry.


## Frontend

- Docker uses Node 24 and `npm ci` with `frontend/package-lock.json` to build the reproducible development image.
- The container starts the existing Vite `dev` script on port 5173. This is not a Vite production build or production server.
- Compose sets `VITE_API_TARGET=http://backend:8080`. Browser requests to relative `/api` paths reach Vite on the frontend origin, and Vite forwards them to the backend service on the Compose network.
- The default browser URL is `http://localhost:5173`. Set `FRONTEND_PORT` in `.env` to avoid a host-port conflict.
- Source is copied into the image with no bind mount, so rebuild the frontend image after changing source.

Start or rebuild the complete development stack with:

```powershell
docker compose up --build
```

See [Gabriel's frontend Compose record](gabriel/infrastructure/frontend-compose.md) for each configuration section, current verification, and runtime limitations.

Browser accessibility tests (#28) run on the host, not in Compose:

```powershell
cd frontend
npm ci
npx playwright install chromium   # once per machine; downloads the browser
npm run test:e2e
```

Playwright starts its own Vite dev server on port 5180 and answers every `/api` request with synthetic data from `frontend/e2e/mockBackend.ts`. No backend, database or real account is needed. The HTML report goes to `frontend/playwright-report`, and failure traces go to `frontend/test-results`; both are ignored by Git. `npm test` (Vitest) does not run these tests. See the [accessibility results log](testing/accessibility/results-log.md).

## Verification and related documentation

The following setup facts were rechecked against GitHub on November 4, 2026. PR #89 (CI) and PR #88 (Flyway identity baseline and PostgreSQL 18.6 Testcontainers) merged into `main` on October 30, followed by the Spring Boot 4.1.2 and springdoc 3.2.0 dependency updates in PRs #92 and #93. The merged CI workflow runs `./mvnw --batch-mode --no-transfer-progress verify`, validates Compose, and builds the backend image. Docker must therefore be available for the applicable Testcontainers integration tests and Compose checks.

The local host must actually select Java 25; changing the Maven project version does not install a JDK. Docker's Java 25 build is an alternative when the engine is available. Port overrides documented above can avoid conflicts with existing services. Choose the local database password before first initialization; changing `.env` later does not reset an existing PostgreSQL volume's credentials.

The October 26 baseline observations remain historical records in [test evidence](testing/test-evidence.md) and [project status](project/status.md); they are not evidence that the current branch has been retested. Hosted configuration, private networking, secrets, and recovery remain prerequisites in [deployment.md](deployment.md). Follow [AGENTS.md](../AGENTS.md) when changing setup or recording new verification.

## Render staging profile (Issue #4)

The isolated deployment branch adds `application-render-staging.properties`; set `SPRING_PROFILES_ACTIVE=render-staging` only in the staging image. This profile binds Spring to `PORT`, trusts the Render reverse-proxy forwarding convention, limits the database pool, disables public OpenAPI, and defaults `APP_REGISTRATION_ENABLED` to false until hosted email delivery has been verified. The existing `.env`/Compose path remains local development. See [Render staging runbook](deployment/render-staging.md) for the exact variable inventory and limits. Do not put database passwords, API keys, or populated Render values in `.env.example`.
