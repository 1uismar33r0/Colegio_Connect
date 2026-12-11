# Usability test plan (I17)

**Issue:** [#46](https://github.com/1uismar33r0/Colegio_Connect/issues/46) (alias [#77](https://github.com/1uismar33r0/Colegio_Connect/issues/77)). **Sessions and results:** [#58](https://github.com/1uismar33r0/Colegio_Connect/issues/58). **Lead:** Luis. **Support:** Cristian (API), Gabriel (privacy tests), per proposal Table 17.
**Status:** Draft, 2026-12-11. It has **not yet been reviewed with the advisor**. Before it goes to the advisor, a team member who did not write it peer-reviews it against the items in Section 6. That peer review doesn't close #46 (decision by Luis, #46 lead, 2026-12-11). No peer feedback or advisor sign-off has been recorded on this revision. Advisor review is the acceptance criterion of #46 (`TC-46-AC1`).

Companion documents: [task scripts](task-scripts.md), [consent form](consent-form.md), [session record](session-record.md).

## 1. What the proposal requires

| Source (approved proposal, SHA-256 `88038171…98c`) | Requirement |
| --- | --- |
| Section 3(b), indicator I17 (p. 7) | "At least 6 representative users complete role-appropriate tasks with at least 80% overall task success." Measured by moderated usability sessions in Week 8. |
| Section 4(e), Resources (p. 10) | "At least six volunteer participants for usability testing." |
| Section 2(b), Table 2 (p. 4) | The four user roles: Student; UPRM Faculty / Office / Department; External Company; Admin / Moderator. |
| Section 2(b), limitations (p. 4) | Colegio Connect does not replace existing processes. "CPSHI review of human-subject research [11]" stays with its current owners. |
| Section 5(f), Table 14 (p. 21) | Synthetic test data: "Development and testing use only generated data." |
| Section 6(b), Table 16 (p. 23) | Sprint 3 (Weeks 5–6): "prepare usability sessions." Sprint 4 (Weeks 7–8): final tests. |
| Section 6(c), Table 17 (p. 24) | Usability preparation (Sprint 3) and final usability tests (Sprint 4) are led by Luis. |
| Section 6(d), Table 18 (pp. 25–26) | Usability: moderated sessions; I17: 6 users, at least 80% task success; Sprint 3 (preparation), Sprint 4. |

This plan covers the Sprint 3 preparation. Running the sessions and reporting I17 belong to #58.

## 2. Participants

At least **six** volunteers. Each acts in the proposal role (Table 2, Figure 3) that matches their real role:

| Proposal role | Minimum | Who is representative | Task script |
| --- | --- | --- | --- |
| Student | 3 | Current UPRM undergraduate or graduate students. At least one is, or has been, on a capstone team, so that person also does the team tasks. | S1–S6, plus T1–T2 for the team member |
| UPRM Faculty / Office / Department | 2 | UPRM professors, researchers or office staff who post or forward opportunities to students. | F1–F3 |
| External Company | 1 | Someone who recruits UPRM students or sponsors capstone projects for an outside organization. | C1–C4 |
| Admin / Moderator | 0 (optional) | Table 2 says this role is held by "authorized UPRM members." A faculty participant may also do these tasks if they agree; a non-team participant is preferred. | M1–M3 |

Admin / Moderator has no minimum because the proposal assigns it to authorized members, not to the general volunteer pool. If no non-team participant does M1–M3, the I17 report says so.

Team members (Cristian, Gabriel, Luis) do not count toward the six. They run the pilot session (Section 5).

**Recruiting.** A short invitation (Section 8) goes out through the advisor and the team's own academic and professional contacts. Nobody is paid, and nobody is required to take part. If no company representative can be recruited by Week 7, the team records that gap and asks the advisor whether a faculty member who has worked with industry sponsors may stand in. The team does not quietly substitute someone.

**Where recruiting records live.** Names, emails and scheduling stay in a private team spreadsheet. They are **never** committed to this repository. The repository only ever holds participant codes (P01, P02, …).

## 3. Tasks and success criteria

The [task scripts](task-scripts.md) give, for each task, the scenario read to the participant, the starting state, the defined end state, and a time limit.

A task attempt is scored as follows:

- **Success:** the participant reaches the defined end state, within the time limit, without help from the facilitator. Re-reading the scenario aloud when asked does not count as help.
- **Failure:** the participant gives up, runs over the time limit, or needs the facilitator to point at a control or explain how to do something. It also counts as a failure if they reach a different end state and believe they are done.
- **Not attempted:** the task could not run (for example, the feature was missing or the environment broke). It is recorded with its reason and left out of the denominator. It is reported separately, because a high not-attempted count weakens the result even when the rate looks good.

**I17 result:** overall task success = successful attempts ÷ attempted tasks, summed over all participants. The target is **at least 80%**, with **at least 6 participants**. Results are also reported per task and per role, so that a weak workflow can't hide behind strong ones.

**Findings.** Any task with a success rate below 50%, and any failure caused by a defect, becomes a GitHub issue that links the participant code and task ID. Accessibility problems seen during sessions also go into the I15 checklist kept for #28.

Secondary measures, recorded but not part of the I17 target: time on task, number of errors or wrong turns, and a 1–5 ease rating after each task.

## 4. Session format

| Item | Plan |
| --- | --- |
| Length | About 45 minutes: 5 for welcome and consent, 30 for tasks, 10 for wrap-up questions. |
| Format | Moderated, in person or by video call, with think-aloud. |
| People | One facilitator, who reads the scripts and stays neutral, and one note-taker. |
| Build | The deployed staging build if one exists by then (#4 hosting is still undecided). Otherwise a local Compose stack on a team laptop. The build commit is recorded for each session. |
| Data | Synthetic only. Each participant receives a pre-created synthetic account for their role, so nobody types their own email or personal details. Synthetic listings, organizations and teams are seeded before every session and reset afterwards. Verification emails go to the synthetic mail catcher (Mailpit), never to a real inbox. |
| Recording | No audio, video or screen recording by default. Notes are written against the participant code. If the team later wants screen recording, the consent form and this plan must change first, and the advisor must review the change. |
| Order | Each role's tasks run in the order of its script, because later tasks depend on earlier ones. A second participant in the same role may run independent tasks in a different order to reduce learning effects. |

## 5. Readiness and pilot

Every task depends on its feature being merged and deployed. The [task scripts](task-scripts.md) list the issue behind each task. One week before the first session:

1. Check each task's issue on main and in the target build, and record any task that cannot run.
2. Run one **pilot** session with a team member on the target build. Fix unclear wording in the scripts and check the time limits. Pilot results do not count toward I17.
3. Seed and reset the synthetic data with a script, and record the script's revision.

If a role's core tasks cannot run, postpone that role's sessions. Don't drop the tasks from the denominator.

## 6. Open items for advisor review

These are the decisions this plan needs from the advisor. The peer reviewer checks the same list first. Recording the advisor review closes `TC-46-AC1`.

1. **CPSHI.** Is a CPSHI determination needed for these course usability sessions before recruiting starts? Sessions use synthetic data and collect no identifying data in the repository. The course professor or UPRM CPSHI office must confirm whether a determination is required. Record the answer and source before recruiting.
2. **Participant mix.** Is the role mix in Section 2 representative enough, including the fallback if no company representative is available?
3. **Success definition.** Are the success rules in Section 3 acceptable, especially that facilitator help counts as failure and that not-attempted tasks are reported but left out of the denominator?
4. **Language.** Should participants get a Spanish version of the scripts and consent form? The English text stays the reviewed source, and any translation is reviewed against it.

## 7. Evidence to keep

For #58, keep these: the peer review record (date, reviewer, changes made) and the advisor review record (date, reviewer, decision), the final scripts and consent text used, the build commit for each session, an anonymized session record per participant ([template](session-record.md)), the aggregate and per-task tables, and the issues opened from findings. Signed consent forms are kept privately by the facilitator, not in this repository.

## 8. Invitation text (draft)

> We are three UPRM students building Colegio Connect, a capstone prototype that puts UPRM opportunities (jobs, internships, co-ops, research and capstone sponsorships) in one place. We are looking for volunteers to try it for about 45 minutes and tell us where it is confusing. You would use a test account with made-up data; we do not record audio or video, and you can stop at any time. We are especially looking for students, faculty or office staff who share opportunities with students, and people who recruit UPRM students for a company. If you are interested, reply to this message and we will find a time.
