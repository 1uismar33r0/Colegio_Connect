# Sponsorship decision contract for pairing (#52/#80)

Proposed tests and interfaces for US15 and I6/I8/I11/I12. Only #50 intake and pre-consent checks exist. Record both programmers, session date, commit range and a different teammate's security review before integration.

## Boundary

Keep the V22 request ID and contact-free history. The pair should add a migration for one terminal decision, actor, timestamp and separate request-specific permission for each consenting person and field. Never infer consent from membership or another member's decision. Confirm the designated contact, permitted fields, revocation and retention rules with the team before coding.

Proposed interfaces for review

- `POST /api/student/interests/{id}/decision` accepts a decision and expected revision. Resolve the actor from the session and the team from the locked request. No recipient IDs or contact values in the body.
- A separate self-consent operation should authorize only the signed-in member's own chosen fields. Start with no fields selected. A company contact read must check acceptance, specific consent, current membership and current approval of the requesting company. Never expand the ordinary receipt, discovery, saved listing, audit payload or email.

## Acceptance tests to implement together

Use the synthetic owner, peer, invited outsider, approved company and second company in `InterestIntegrationTest`. Compare serialized keys and sentinel values in both API and Chromium.

| Scenario | Expected result |
| --- | --- |
| Pending, declined or accepted without individual consent | Zero private fields, including on direct reads and after reload. |
| Invited, removed, unrelated, suspended or role-revoked actor attempts either decision | Denied with no mutation, success audit or email. Repeat with an existing session. |
| Two eligible members race opposite decisions or replay a stale request | One terminal transition, one attributed audit event and one post-commit notification. No email after rollback. |
| Owner accepts and consents only to their own email | Only that field reaches the approved requesting company. No peer address, alias, profile, roster or user IDs. |
| Second company, revoked representative or withdrawn approval | No disclosure, even with the correct request ID. |
| Contact permission withdrawn, student leaves or becomes ineligible | Subsequent reads reveal no fields for that person. |
| Project hidden or closed during decision | Fail closed pending a reviewed lifecycle rule. No stale content or notification. |

The current automated precondition `offerCannotSupplyAcceptanceOrConsentForAnotherPerson` checks that intake cannot manufacture consent. None of the decision or release cases above count as passed.
