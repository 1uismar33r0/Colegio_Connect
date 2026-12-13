# Sponsorship decision contract for pairing (#52/#80)

Proposed tests and interfaces for US15 and I6/I8/I11/I12. Only #50 intake and pre-consent checks exist. Record both programmers, session date, commit range and a different teammate's security review before integration.

## Boundary

The [draft contract](sponsorship-pairing.openapi.json) is separate from the running API. V22 permits only PENDING. Examples use EMAIL and revision zero. Reconcile fields, recipients, consent order, withdrawal, retention and re-consent with proposal pages 4-8, 20-23 and the team before implementation.

Use the signed-in actor and locked request. Require affirmative, field-specific self-consent from the individual student and the company representative. No one can authorize a teammate's or colleague's data. Keep history, discovery, saved rows, logs and notifications contact-free. Recheck current roles, membership, account and company eligibility for each disclosure. Use AuditService inside the decision transaction and NotificationService after commit.

Run `./mvnw.cmd -Dtest=SponsorshipPairingContract test` in backend during pairing. The proposed HTTP tests are outside default discovery until handlers exist. Reconcile the payloads and fixtures with the agreed policy, add mutual disclosure and one-sided cases, then promote the contract into the regular suite. The React ContactReview preview uses synthetic values with no network action.

## Acceptance tests to implement together

Use the synthetic owner, peer, invited outsider, approved company and second company in `InterestIntegrationTest`. Compare serialized keys and sentinel values in both API and Chromium.

| Scenario | Expected result |
| --- | --- |
| Pending, declined or accepted without individual consent | Zero private fields, including on direct reads and after reload. |
| Invited, removed, unrelated, suspended or role-revoked actor attempts either decision | Denied with no mutation, success audit or email. Repeat with an existing session. |
| Two eligible members race opposite decisions or replay a stale request | One terminal transition, one attributed audit event and one post-commit notification. No email after rollback. |
| Owner and representative both explicitly authorize their own email | Only that field reaches the approved requesting company. No peer address, alias, profile, roster or user IDs. |
| Second company, revoked representative or withdrawn approval | No disclosure, even with the correct request ID. |
| Membership or eligibility lost | Subsequent reads reveal no fields for that person. Agree withdrawal rules separately. |
| Project hidden or closed during decision | Fail closed pending a reviewed lifecycle rule. No stale content or notification. |

The current automated precondition `offerCannotSupplyAcceptanceOrConsentForAnotherPerson` checks that intake cannot manufacture consent. SponsorshipPrivacyTest checks receipt allowlists and rollback. No decision or release result is claimed.
