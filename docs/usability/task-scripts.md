# Usability task scripts (I17)

Part of the [usability test plan](plan.md) (#46). Facilitators read the **Scenario** to the participant word for word. Everything else in this file is for the facilitator and note-taker only.

Every task uses the synthetic seed data and the synthetic account prepared for that participant's role. Before a session, check the **Depends on** column: a task whose issue is not merged and deployed in the session build is recorded as *Not attempted* (see [plan §3](plan.md#3-tasks-and-success-criteria)), not dropped.

**Time limit:** about twice the time the pilot took, rounded up to a whole minute. The values below are starting estimates that the pilot replaces.

## Shared rules for the facilitator

- Say: *"We are testing the website, not you. Please think aloud as you go. I can't help with the tasks, but you can stop or skip any task."*
- Don't point at controls and don't name them. If asked how to do something, answer *"What would you try?"* Telling the participant how is a failure for that task.
- Stop the task at the time limit, record the result, and move on.
- After each task, ask: *"How easy was that, from 1 (very hard) to 5 (very easy)?"*

## Student (participants P-S)

| ID | User story | Depends on | Scenario (read aloud) | Start | Success end state | Limit |
| --- | --- | --- | --- | --- | --- | --- |
| S1 | US1 | #7, #14 | "You are a new UPRM student. Create an account with the test email on your card and confirm it with the code that arrives." | Home page, signed out; card with a synthetic `@upr.edu` address; Mailpit open in another tab for the facilitator | Signed in as the new, verified account | 5 min |
| S2 | US6 | #21, #22 | "Find internships that are still open to students and that close on or before *[seeded date]*." | Signed in, Discover page | Feed shows only the seeded matching internships, with the category and deadline filters applied | 3 min |
| S3 | US6 | #21, #22 | "Open the *[seeded title]* opportunity and tell me who posted it, whether that publisher is verified, and when it closes." | Result of S2 | Detail view open; participant states the correct source, trust label and deadline | 3 min |
| S4 | US7 | #23 | "Keep that opportunity so you can find it again later, then go find it again from somewhere else on the site." | Detail view from S3 | Listing saved and reopened from the saved list | 3 min |
| S5 | US8 | #31 | "Respond to *[seeded listing]*. Share your name and major, but not your phone number." | Signed in, any page | Response submitted with exactly the chosen fields shared; confirmation visible | 5 min |
| S6 | US10 | #37 | "The listing *[seeded suspicious title]* looks like a scam to you. Tell the site." | Signed in, Discover page | Report submitted for that listing with a reason; confirmation visible | 3 min |

## Student on a capstone team (one P-S participant, after S1–S6)

| ID | User story | Depends on | Scenario (read aloud) | Start | Success end state | Limit |
| --- | --- | --- | --- | --- | --- | --- |
| T1 | US13 | #48 | "Your capstone team needs a sponsor for a water-quality sensor project. Publish your project and say what support you need." | Signed in as the synthetic team owner | Team project published with a support need, visible as a verified student project | 6 min |
| T2 | US15 | #52 | "A company has sent your team an interest request. Decide whether to accept it, and accept it." | Seeded pending interest request for the team | Request accepted; participant can say what the company can now see | 4 min |

## UPRM Faculty / Office / Department (participants P-F)

| ID | User story | Depends on | Scenario (read aloud) | Start | Success end state | Limit |
| --- | --- | --- | --- | --- | --- | --- |
| F1 | US5 | #18, #20 | "Your lab needs participants for a study. Post the opportunity so students can find it, closing *[date]*." | Signed in as the synthetic institutional publisher | Research-participation listing created with that deadline and submitted or published | 6 min |
| F2 | US5, Figure 4 | #19, #20 | "The study is now full. Make sure students can no longer respond to it." | Listing from F1, or a seeded published listing | Listing closed; participant confirms it no longer accepts responses | 3 min |
| F3 | US9 | #33 | "Find out which students responded to *[seeded listing]* and what they shared." | Seeded listing with synthetic responses | Respondent list open for that listing; participant reads one respondent's shared fields | 3 min |

## External Company (participants P-C)

| ID | User story | Depends on | Scenario (read aloud) | Start | Success end state | Limit |
| --- | --- | --- | --- | --- | --- | --- |
| C1 | US3 | #16 | "Your company wants to post on Colegio Connect. Register it and ask for approval." | Home page, signed out; synthetic company email on a card | Organization registered and shown as pending approval | 5 min |
| C2 | US5, US12 | #20, #42 | "Your company has been approved. Post a summer internship, and post a capstone project call for a mobile app." | Signed in as a synthetic approved company | Both listings created and submitted or published | 8 min |
| C3 | US9 | #33 | "See which students responded to your internship." | Seeded internship with synthetic responses | Respondent list open; participant notes they see only the shared fields | 3 min |
| C4 | US14 | #50 | "Find a student capstone project that matches your company and tell the team you are interested." | Seeded student projects | Express Interest sent to a seeded project; confirmation visible | 4 min |

## Admin / Moderator (optional participants P-M)

| ID | User story | Depends on | Scenario (read aloud) | Start | Success end state | Limit |
| --- | --- | --- | --- | --- | --- | --- |
| M1 | US4 | #16 | "A company is waiting for approval. Check its request and approve it." | Signed in as the synthetic moderator; seeded pending company | Company approved; participant can find the decision afterwards | 4 min |
| M2 | US11 | #39 | "A listing has been reported several times. Review it and hide it from students." | Seeded reported listing | Listing hidden; participant confirms the action is recorded | 4 min |
| M3 | US2 | #10/#43 | "Give the designated test staff member the institutional role for the sample office, then assign the moderator role to the second designated test account. Check both assignments." | Authorized moderator in an isolated session, two verified synthetic UPRM accounts and one named test office; facilitator records initial assignments | Institutional grant is scoped to the named office and the second account has the global moderator role after refresh. No unrelated assignments change. Facilitator restores the initial assignments before the next session. | 4 min |

## Wrap-up questions (all participants)

1. What was the hardest part of what you did today?
2. Was anything about who posted an opportunity, or who can see your information, unclear?
3. Is there anything you expected to find and didn't?

Answers go in the session record under the participant code. No names.
