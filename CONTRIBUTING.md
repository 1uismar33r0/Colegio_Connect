# Contributing to Colegio Connect

This is a three-person capstone project. Keep changes small enough for another team member to review, and coordinate changes that cross backend, frontend, and infrastructure ownership.

Follow the shared [development and documentation policy](AGENTS.md): inspect, align with the approved proposal, check issues/dependencies, plan, implement, test, document and review. Update only the records affected by the change. See [project status](docs/project/status.md) for dated implementation and CI integration evidence; the policy defines how to preserve acceptance, progress, incident and test records without redundant reports.

## Branches and pull requests

1. Start a short-lived branch from the latest `main`. Use a descriptive name such as `chore/issue-1-repository-foundation`.
2. Keep each pull request focused on one issue or a closely related set of changes. Link the issue in the description.
3. Describe what changed, how you verified it, and any remaining work or decisions. Use the pull request template.
4. Request review from at least one other team member. Address review feedback before merging.
5. Do not push directly to `main`. Once branch protection is configured, GitHub will enforce review and passing required checks. Until then, follow this rule as a team convention.

## Definition of Done

- Another team member has reviewed the change.
- Relevant tests or checks pass locally and, once available, in CI.
- Documentation is updated when setup, behavior, or configuration changes.
- OpenAPI documentation is updated when an API contract changes.
- No secrets or populated local environment files are committed.

## Continuous integration

The CI workflow runs on every push and pull request and supports manual dispatch. Backend runs Java 25 Maven verification. Frontend runs lint, formatting, type checks, unit and Chromium tests, generated API type checks and the production build. Container validates Compose and builds the backend image. The aggregate `CI Gate` succeeds only when all three jobs succeed. Main pushes also archive the image.

### Owner setup for #1/#24 and #2/#27

On December 11, 2026 the public repository's main branch at `ee34ea5feb15210dac0ca6d394163e4b6dd7d0b1` returned `protected: false`. Both the ruleset list and the effective branch rules were empty. Green CI and existing CODEOWNERS entries alone leave the merge controls unenforced.

1. With repository administration permission, open **Settings ? Rules ? Rulesets ? New branch ruleset**. Name the rule, choose **Active**, target the default branch (`main`), and leave the bypass list empty.
2. Enable **Require a pull request before merging**, set **Required approvals** to **1**, and dismiss stale approvals when new reviewable commits are pushed. Require code-owner review for owned paths. Confirm the owners in `.github/CODEOWNERS` have write access and eligible teammate coverage, including for changes authored by a listed owner. Team security pairing and named human review still need evidence in the PR.
3. Enable **Require status checks to pass**. Select **CI Gate** from **GitHub Actions**, and require branches to be up to date before merging. Preserve merge commits for stacked PRs. Keep force-push and branch-deletion protection enabled.
4. After authorized activation, read back the effective rules with `gh api repos/1uismar33r0/Colegio_Connect/rules/branches/main`. Check the required count, source and context. On a reviewable PR, verify GitHub blocks merge before teammate approval and while CI is failing or pending. Record the PR, exact head, check, review and enforcement result under #1 and #2. A direct-push denial test requires a separately authorized controlled procedure.

The configured frontend and backend owners are currently single individuals. Confirm a second eligible code owner for self-authored changes before switching on mandatory code-owner approval. [GitHub ruleset reference](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets)

## Working across areas

Cristian owns backend and database initialization; Luis owns frontend initialization; Gabriel owns the shared environment, security, and CI/CD setup. Agree on shared interfaces and configuration needs in a pull request or issue discussion before depending on them. Do not add application dependencies, database entities, or API conventions in another owner's area without coordinating with that owner.
