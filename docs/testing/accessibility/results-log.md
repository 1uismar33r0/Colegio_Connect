# Accessibility results per sprint

Issue #28 (alias #68), indicator **I15**. The goal is 0 unresolved Critical or Serious findings by Week 8, with checks in Weeks 4, 6 and 8 ([approved proposal](../../project/sources/approved-proposal.pdf), Table 4, p. 7).

The automated part is `npm run test:e2e` in `frontend/`:

- axe-core with WCAG 2.0/2.1 A and AA plus WCAG 2.2 AA rules, in Chromium with layout and color, over the pages listed in `frontend/e2e/a11y.spec.ts`.
- The keyboard flows in `frontend/e2e/keyboard.spec.ts`.

The run fails on any Critical or Serious finding. Every finding, at any impact, is saved in the HTML report (`frontend/playwright-report`).

The manual part is the [keyboard checklist](keyboard-checklist.md).

## How to add a run

Add one row per run. A run is accepted only with its revision and environment. Each finding gets an issue link and a state: Open, Fixed (with the fixing revision), or Accepted (with the reason and who accepted it). Never copy results from an earlier revision.

## Runs

| Date | Sprint / week | Revision | Kind | Environment | Scope | Critical | Serious | Moderate / minor | Findings and follow-up | By |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 2026-12-13 | Pre-demo, #22/#28 | Main application `13f7c85` and RC `00fb913`, driver `e65a31e` | Automated, live UI | Windows, Chromium 160.0.8195.19, Spring, PostgreSQL 18.6 | Six scans per build covering both draft forms, filtered call details, report dialog, student and publisher responses. Keyboard search, category, filter submission, detail toggle, report open and Escape focus return | 0 | 0 | 0 | [TE-38](../test-evidence.md#te-38). No manual or Week 8 sign-off. | Codex |
| 2026-12-11 | Baseline for #28 (local branch, before CI) | `feat/issue-22-discovery-ui`, working tree after `9d1b27e` (see [TE-27](../test-evidence.md#te-27)) | Automated: axe + keyboard flows | Windows 11, Playwright 1.66.0, Chromium (Desktop Chrome profile), Vite dev server, mocked synthetic API | 17 page states (anonymous pages, Discover states, student, institution, company, moderation) and 2 keyboard flows | 0 | 0 | 0 | None. Mutation check: a low-contrast hint color failed 16 of 17 scans as Serious `color-contrast`; an unlinked Keyword label was missed by axe (the placeholder gives a name) but failed the keyboard flow | Luis, assisted by Claude Code |
| — | Week 4 / 6 / 8 manual keyboard checks | — | Manual checklist | — | All checklist rows | — | — | — | **Not yet performed.** Needs a team member at a keyboard; record each row's Pass/Fail/N/A here | — |

## Known limits of the automated run

- **Data is mocked.** The browser tests answer `/api` with synthetic data, so they check the rendered UI, not backend behavior. Pages whose data the mock does not provide (company publishing, applicant detail, moderation decisions, account restrictions) are not scanned yet.
- **axe scans the states it is shown.** States that need extra interaction (open forms, error states for every page, the mobile layout) need their own cases.
- **Some keys can't be automated.** Headless Chromium does not map browser-UI shortcuts such as Alt+Left to history, so the Back step calls history directly. The manual check covers the real shortcut.
- **Not in CI yet.** CI does not run Playwright. Adding it to `.github/workflows/ci.yml` is coordinated with Gabriel (CI owner).
