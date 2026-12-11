# Keyboard-only checklist for primary workflows

Issue #28 (alias #68) and #22 AC1. Indicator **I15** ([approved proposal](../../project/sources/approved-proposal.pdf), Table 4, p. 7): "0 unresolved Critical or Serious accessibility findings (WCAG 2.2 AA), and all primary workflows can be completed using only the keyboard", measured in Weeks 4, 6 and 8 with axe-core and a manual keyboard check. From Sprint 2 on, the check runs at the end of each sprint (p. 25). Record every run in the [results log](results-log.md).

## How to run it

- Use a desktop browser with the mouse or trackpad put away. Record the browser and version.
- Use only Tab, Shift+Tab, Enter, Space, the arrow keys, Escape, Home/End, and the browser's own shortcuts (Alt+Left for Back).
- Use synthetic accounts and data only: the local Compose stack, or the Playwright mock. No real student information.
- For every step, check that:
  - **Reachable:** focus reaches the control in a sensible order, with nothing skipped or trapped.
  - **Visible:** the focused control shows the focus ring (`--focus-ring`, 3 px).
  - **Operable:** the expected key does the action.
  - **Announced:** results, errors and state changes reach the status region or an alert.
- Mark each row **Pass**, **Fail** (open an issue and link it in the log) or **N/A** (with the reason, such as a page that does not exist yet).

"Auto" names the Playwright test that also covers the row: `keyboard.spec.ts` in `frontend/e2e/`. Automation does not replace the manual run, because it cannot judge order, readability or whether focus is easy to see.

## Every page

| # | Step | Expected | Auto |
| --- | --- | --- | --- |
| G1 | Press Tab once after the page loads | "Skip to main content" appears and Enter moves focus to the main region | — |
| G2 | Tab through the header and sidebar | Every link is reachable in visual order, and the current section is identifiable | — |
| G3 | After a route change | Focus moves to the main region, and the page title changes | — |
| G4 | Throughout | No focus trap outside an open dialog, and no control reachable only by mouse | partly |

## Sign in and account creation

| # | Step | Expected | Auto |
| --- | --- | --- | --- |
| A1 | Open a protected page while signed out | Sign in page appears; Email takes input after Tab | sign-in step |
| A2 | Type the email, Tab, type the password, Enter | Signs in and returns to the requested page | sign-in step |
| A3 | Submit with an empty or invalid field | Error is announced and focus moves to the first invalid field | — |
| A4 | Create account → Verify email by keyboard | Each field, the code input and Resend are reachable and operable | — |
| A5 | Sign out from the header | Session ends; focus lands on a sensible element | — |

## Discovery (student)

| # | Step | Expected | Auto |
| --- | --- | --- | --- |
| D1 | Tab to Keyword, type, Tab to Category, choose with the arrow keys | Values change without opening a mouse-only popup | search step |
| D2 | Tab to Publisher and Closes on or before; set a date by keyboard | Date field accepts typed or arrow-key input | — |
| D3 | Enter on Apply filters | Result count is announced; focus stays on Apply filters; URL shows the filters | search step |
| D4 | Enter on More filters, type an invalid organization ID, Enter | Disclosure opens; error shown; focus returns to the field | pager test |
| D5 | Tab to a card's View details, press Enter, then Space | Details open, then close; the button shows its expanded state | details step |
| D6 | With details open on an internship, Tab into the Apply form | Shared-field checkboxes toggle with Space; Submit works with Enter | — |
| D7 | Report listing: Enter, Escape, Enter again, type a reason, Tab, Enter | Dialog takes focus; Escape returns focus to the button; submitting announces "Report received." | report step |
| D8 | Tab to Next page and press Enter | Next page loads and its count is announced | pager test |
| D9 | Alt+Left (browser Back) | Previous filters and results return, and the fields match | Back step (history call) |
| D10 | Tab to View my responses | Opens the responses page | — |

## Responses and profile (student)

| # | Step | Expected | Auto |
| --- | --- | --- | --- |
| R1 | My applications: reach every card action | Accept, decline and withdraw are reachable and confirm by keyboard | — |
| R2 | Application profile: change both selects and save | Saved state is announced | — |

## Publisher and office pages

| # | Step | Expected | Auto |
| --- | --- | --- | --- |
| P1 | Company dashboard: reach each listing and its applicants | Applicant list and detail open by keyboard | — |
| P2 | Company publishing form: fill, save draft, submit | Every field, including category-specific ones, is reachable; errors are announced | — |
| P3 | Institution overview: reach every listing row and action | All rows and actions reachable | — |

## Moderation and administration

| # | Step | Expected | Auto |
| --- | --- | --- | --- |
| M1 | Review queue: open an item, approve or reject with a reason | Decision controls reachable; result announced | — |
| M2 | Accounts: assign and revoke a role | Form and confirmation work by keyboard | — |
| M3 | Audit log: page through events | Pager reachable and announced | — |
