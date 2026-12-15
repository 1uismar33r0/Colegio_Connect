# Colegio Connect

Colegio Connect brings academic and professional opportunities at the University of Puerto Rico at Mayagüez (UPRM) into one searchable platform. Students can apply to an opportunity or publish a capstone project to seek sponsorship. They choose which profile fields to share with each application.

**[Open Colegio Connect on Render](https://colegio-connect.onrender.com)** · [Run locally](#quick-start-with-docker-compose) · [View test results](#testing-and-quality-assurance)

The hosted application may take a few minutes to wake up. Public registration is restricted. For a self-contained walkthrough, use Docker Compose and the local Mailpit inbox.

## Implemented features

- **Discovery** — Search by keyword, filter by category, publisher or deadline, inspect the source label and save listings for later.
- **Applications** — Share study area and study level independently, track responses, accept or decline contact requests and withdraw applications. Both parties see each other's email addresses only after the student accepts a request.
- **Publishing** — Create, edit, submit, close and renew listings. The six categories are jobs, internships, COOP positions, research positions, research participation and capstone sponsorships.
- **Capstone projects** — Form a team, invite students and submit a project for review. Approved companies can discover published projects and offer support. Sponsorship requests currently stop at **pending**.
- **Moderation** — Review companies and submissions, investigate reports and inspect audit history. Three eligible reports from distinct users automatically hide a listing pending review.

## User roles and permissions

Spring Security checks the session and account status. The API also checks roles, organization membership, ownership, approval and consent for the requested action.

| Role | Access |
| --- | --- |
| Student | Discover, save, report and apply to listings. Manage personal responses and participate in capstone teams. |
| University office or department representative | Publish in all six categories for an assigned institution and review responses to their own listings. |
| Company representative | After approval, publish jobs, internships, COOP positions and capstone calls. Review responses to their own listings and express interest in student projects. |
| Moderator | Create institutional organizations, assign roles, review companies and listings, clear holds, suspend accounts and inspect audit events. |

## System architecture

```mermaid
flowchart LR
    UI["React application in the browser"] -->|REST API| API["Spring Boot and Spring Security"]
    API -->|Read and write| DB[(PostgreSQL)]
    FW["Flyway at startup"] -->|Migrate schema| DB
    API -->|Local SMTP| MP["Mailpit"]
    API -->|Hosted HTTPS| GM["Gmail API"]
```

In development, Vite proxies `/api` to Spring Boot. On Render, Spring Boot serves the compiled frontend and API from the same origin. The browser uses session cookies and sends a CSRF token with requests that change data.

### Technology stack

| Layer | Tools |
| --- | --- |
| Frontend | React, TypeScript, Vite, React Router, generated OpenAPI types |
| Backend | Java 25, Spring Boot 4.2.0, Spring Security, Maven Wrapper |
| Data | PostgreSQL 18, Flyway, Spring Data JPA and JDBC |
| Testing | JUnit, Testcontainers, Vitest, Playwright, axe-core and k6 |
| Delivery | Docker Compose, GitHub Actions and Render |

### Repository structure

| Path | Contents |
| --- | --- |
| [frontend/](frontend/) | React application, API contract, generated types and browser tests |
| [backend/](backend/) | REST API, security, integration tests and [database migrations](backend/src/main/resources/db/migration/) |
| [compose.yaml](compose.yaml) | Four-service local environment |
| [infra/render/](infra/render/) | Container startup and deployment checks |
| [scripts/](scripts/) and [load-tests/](load-tests/) | Workflow checks, recovery scripts and discovery workload |
| [.github/workflows/](.github/workflows/) | CI and performance workflows |
| [docs/](docs/) | Requirements, decisions, runbooks and evidence |

## Quick start with Docker Compose

**Prerequisites** — Install Git and Docker Desktop or Docker Engine with the Compose plugin. Start Docker with Linux containers enabled. The containers supply Java, Node.js and PostgreSQL.

```sh
git clone https://github.com/1uismar33r0/Colegio_Connect.git
cd Colegio_Connect
cp .env.example .env
```

In PowerShell, use `Copy-Item .env.example .env` for the last command.

### Environment configuration

Open `.env` and replace the sample `POSTGRES_PASSWORD` with a unique local password **before the first start**. Keep `POSTGRES_DB` and `POSTGRES_USER` nonempty. The sample ports work unless another process uses them. Leave the optional moderator bootstrap setting blank for ordinary registration.

Keep `.env` out of Git. Local mail stays in Mailpit, so no Gmail credentials are required. See the [environment guide](docs/environment.md) for port overrides and host-based development.

Run these commands from the repository root.

```sh
docker compose config --quiet
docker compose up --build -d --wait
docker compose ps
```

Flyway applies migrations when the backend starts. If startup fails, inspect `docker compose logs backend postgres`. Run `docker compose down` to stop the stack and retain the database volume.

### Local application URLs

| Service | Default URL |
| --- | --- |
| Web application | <http://localhost:5173> |
| Registration | <http://localhost:5173/register> |
| Mailpit inbox | <http://localhost:8025> |
| Backend health | <http://localhost:8080/actuator/health> |
| OpenAPI document | <http://localhost:8080/v3/api-docs> |
| Swagger UI | <http://localhost:8080/swagger-ui/index.html> |

### Registration and email verification with Mailpit

1. Open **Create account** and select **UPRM student or staff**. Use a synthetic address ending in `@upr.edu` for local testing.
2. Submit the form, open Mailpit and find the verification message for that address.
3. Enter the six-digit code in the application, select **Verify email** and sign in. Verified UPRM accounts receive the Student role.
4. Open **Profile** to set both study fields. A fresh database has no listings. To publish one, first set up a moderator and an institutional representative.

On a fresh local database, set `APP_BOOTSTRAP_ADMIN_EMAIL` in `.env` to a verified UPRM account and run `docker compose up -d --force-recreate backend`. Once the moderator signs in successfully, clear the setting and recreate the backend again. In **Moderation → Organizations**, create an office or department. Under **Accounts**, assign a second verified user to that organization. Sign in again as that user and open **My opportunities**.

For the company workflow, select **Company representative** at registration and supply an organization name and description. Email verification creates a pending company. A moderator must approve it before it can publish.

## Testing and quality assurance

The [December 14, 2026 CI run](https://github.com/1uismar33r0/Colegio_Connect/actions/runs/49332084028) passed **626 automated tests** at `ce9f9b9` on GitHub Actions.

| Suite | Passed | Scope |
| --- | ---: | --- |
| Backend | 350 | Unit and PostgreSQL integration tests, including authorization and privacy |
| Frontend | 252 | Vitest component and application tests |
| Browser | 24 | Chromium discovery, keyboard and accessibility checks with a [mock API](frontend/e2e/mockBackend.ts) |

To reproduce the checks outside Compose, use JDK 25, Node.js 24 and a running Docker engine for Testcontainers. Run each block from the repository root. On Windows, use `.\mvnw.cmd verify` inside `backend`.

```sh
cd backend
./mvnw verify
```

```sh
cd frontend
npm ci
npm run lint
npm run format:check
npm run typecheck
npm test
npm run api:gen
git diff --exit-code -- src/api/schema.d.ts
npm run build
npx playwright install --with-deps chromium
npm run test:e2e
```

### Local discovery performance

Both k6 runs used 25 concurrent authenticated virtual users, synthetic data, a 30-second warm-up and a 120-second measurement window. These same-host results do not establish Render latency or capacity.

| Run | Measured requests | p95 latency | HTTP 5xx |
| --- | ---: | ---: | ---: |
| [December 11, 2026](docs/results/2026-12-11-discovery.md) · application `ee34ea5` | 11,762 | 6.498 ms | 0 |
| [December 13, 2026](https://github.com/1uismar33r0/Colegio_Connect/blob/6211550/docs/results/2026-12-13-discovery.json) · release candidate `9e3a858` | 11,750 | 7.015 ms | 0 |

## Deployment overview

On December 14, 2026, Render deployed `ce9f9b9` from the staging branch at the same revision as `main`. The [Render Dockerfile](Dockerfile.render) builds the frontend and packages it with the Spring Boot application. Flyway upgraded the managed PostgreSQL database from V17 to V23. The [readiness endpoint](https://colegio-connect.onrender.com/actuator/health/readiness) checks application readiness and database connectivity.

Deployments are manual. Follow the [Render runbook](docs/deployment/render-staging.md) for configuration, migration checks and recovery.

## Known limitations

- [Sponsorship decisions (#52)](https://github.com/1uismar33r0/Colegio_Connect/issues/52) and team contact release remain incomplete. Individual contact decisions work for ordinary applications.
- The hosted Gmail integration still needs confirmed inbox delivery. Public signup remains gated, and the authenticated demonstration has been rehearsed locally. The CI browser suite does not verify the hosted workflow.
- Hosted load testing and final usability validation remain outstanding.

## Technical documentation

- [Approved proposal](docs/project/sources/approved-proposal.pdf) and [requirements traceability](docs/project/traceability.md)
- [API contract](frontend/openapi/openapi.json) and [authorization policy](docs/security/policy-matrix.md)
- [Test evidence](docs/testing/test-evidence.md) and [accessibility results](docs/testing/accessibility/results-log.md)
- [Deployment prerequisites](docs/deployment.md) and [contributing guidelines](CONTRIBUTING.md)

## Development team

**University of Puerto Rico at Mayagüez** · Department of Computer Science and Engineering

CIIC/INSO 4151 – Capstone · Fall 2026 · Faculty Advisor: Fernando Torre

| Team member | Selected contributions |
| --- | --- |
| Gabriel E. E. Rodríguez Rodríguez | CI and deployment, Gmail integration, security headers and privacy regression tests |
| Cristian J. Massini Pérez | Backend and database foundations, account verification, institutional publishing and application responses |
| Luis A. Marrero Morales | Frontend and user experience, discovery and search, saved opportunities and institutional organization management |
