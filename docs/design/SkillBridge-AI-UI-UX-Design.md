# SkillBridge AI — Interface and interaction design

**Design review 0.1 · 25 December 2026 · V1–V3**

A student has two hours to prepare for a Java full-stack internship. When they open SkillBridge AI, they should immediately see what to practise, how long it will take and how to check their work. If they miss a day, they should be able to fix the schedule without losing earlier progress.

![Desktop overview and phone study plan for the same student on the same day](SkillBridge-AI-Workspace.png)

[Download the interactive design](SkillBridge-AI-UI-Prototype.html) and open it locally in a browser. The HTML works on its own. For a repository review, keep these three files together under `docs/design/` so the relative links work. Use fictional information.

## 1. Try a student journey

The preview opens on Thursday 24 December 2026, the second day of a three-day plan. The dates stay fixed so reviewers can reproduce the example. The proposed application will use the student's local calendar.

| Try this | What to look for |
| --- | --- |
| On Overview, open **Handle an unknown skill**. | A reason, a 60-minute estimate and a concrete check appear. An unknown skill should return HTTP 404. |
| Choose **Mark complete**. | Study plan progress moves from 2 of 5 to 3 of 5. Coverage stays at 3 of 6. |
| Reload the file. Open **My profile**, add `React.js` and choose **Save profile**. Open **Skill gaps**. | React now matches. Coverage rises to 4 of 6, rounded to 67%. The earlier plan is still available for review. |
| Reload. Choose **Try a missed day**. On a phone, open **Demo** first. | The sample moves to Friday 25 December. Two exercises fit into 120 minutes. One hour remains unscheduled. |
| Enter **180** under Minutes per day. Choose **Cancel**. | The preview fits all three exercises. Cancelling leaves the saved limit at 120 minutes and keeps both earlier completions. |
| Choose **Adjust plan**, enter **180** again and choose **Confirm plan**. | Friday now has 180 of 180 minutes scheduled. The two earlier completions remain. |
| Open **Demo options** and choose **Preview registration**. | Creating a sample account opens an empty workspace. Set a goal, choose the sample job, confirm the requirements and preview a first plan. |

Reloading resets all edits. The demo controls belong only in this design review. The sign-in and registration screens use read-only examples. No account is created, and no content is submitted to a server.

## 2. Navigation and screens

Students return most often to today's work. The first two destinations are Overview and Study plan. The other three explain or change what appears there. The labels in parentheses are the shorter phone labels. Routes below are proposals for the React application.

| Screen | Student decision and primary action | Requirements |
| --- | --- | --- |
| Sign in · `/login` | Return to the workspace. Offer **Create account** to new students. | FR-02 |
| Create account · `/register` | Enter email and password. On success, direct the student to profile setup. | FR-01 |
| Overview (Home) · `/` | Open an exercise or **View study plan**. With an incomplete setup, offer the next missing step. | FR-03, FR-07, FR-10, FR-11 |
| Study plan (Plan) · `/plan` | Review today's budget, later days, missed tasks, unscheduled work and completions. **Adjust plan** opens a preview. | FR-09–13 |
| Skill gaps (Gaps) · `/gaps` | Inspect coverage and the three skill groups. Edit the source data or preview a plan. | FR-07, FR-08 |
| Target job (Job) · `/job` | Paste one description, choose **Find skills**, fix suggestions and **Confirm requirements**. | FR-05, FR-06 |
| My profile (Profile) · `/profile` | Save education and skills together. Save the study goal separately. The account menu also offers sign-out. | FR-02–04 |
| Exercise details · dialog | Decide whether the completion check has been met. If a prerequisite is missing, open it first. | FR-09, FR-11 |
| Review schedule · dialog | Compare proposed dates and unscheduled work with the approved plan. **Confirm plan** applies the proposal. | FR-12, FR-13 |

**First visit.** Start with one setup action. Request a target role, a last study day and the available minutes per day. Education is optional and an empty skill list is valid. After job confirmation, show the comparison before offering a study plan.

**Return visit.** Show the current role, deadline and available time together. List today's exercises ahead of charts on narrow screens. Each row opens the details, so selecting a row cannot accidentally complete work. A short line under the list previews the next study session.

## 3. Make each number explainable

| Measure | Starting example | What changes it |
| --- | --- | --- |
| Study plan progress | 2 completed exercises ÷ 5 exercises in the plan = **40%** | Recording completion or approving a plan with a different exercise list |
| Required skill coverage | 3 matched required skills ÷ 6 distinct required skills = **50%** | Saving profile skills or confirming revised job requirements |
| Today's workload | 2 remaining exercises × 60 minutes = **120 minutes** | Completing work or approving a revised schedule |

Show the count under each ring. A student can explain a percentage without relying on the chart colour. Coverage describes self-reported overlap with a job description. It cannot establish proficiency or predict a hiring outcome.

The sample profile includes Java, SQL, Git and JavaScript. The job requires Java, SQL, Git, REST APIs, Spring Boot and React. Docker is preferred. JavaScript does not satisfy the Java requirement. `React.js` is an alias of React. A single name cannot count in two categories.

- With zero confirmed required skills, show a review prompt and no percentage.
- With at least one requirement and an empty profile, show 0%.
- When all required skills match, show 100% and offer to review the profile or choose another job. A regenerated plan needs no new exercises.
- Keep deferred exercises in the progress denominator. A gap without a catalogue exercise stays visible separately.

## 4. What a missed day changes

The approved plan starts with HTTP and REST (A), then a Spring Boot endpoint (B) on 23 December. Both are complete. Handling a missing skill (C) and displaying the list in React (D) were due on 24 December. The final error screen (E) needs both C and D. Each exercise takes 60 minutes.

On 25 December the planner has 180 minutes of unfinished work. Opening the plan automatically proposes a revision. Show the old date next to any changed assignment, the proposed date or reason it cannot fit, and the saved limit alongside the editable one.

| Proposed choice | 25 December | 26 December | Work still outside the schedule |
| --- | --- | --- | --- |
| Keep 120 minutes and the original deadline | C, D | Outside window | E needs 60 minutes |
| Raise the limit to 180 minutes | C, D, E | Outside window | None |
| Keep 120 minutes and extend the deadline by one day | C, D | E | None |
| Defer C and keep the original deadline | D | Outside window | C is deferred. E needs C first. |

The student can change their mind. **Include** reverses a deferral in the preview. **Cancel**, the close button and Escape dismiss the preview. The date of the missed day stays in the past, and the saved plan stays intact. The student can reopen **Adjust plan** later.

A completed exercise already used some of today's time. Deduct its estimated minutes before placing anything else. Place each remaining exercise whole, in prerequisite order. When two are ready together, use catalogue order. Keep an explanation beside each deferred, blocked, oversized or out-of-time exercise.

## 5. Visual identity and layout

The bridge in the logo and the goal banner connects the current profile with the target role. Use the illustration on the overview and wide sign-in layout. Keep forms and lists plain so long skill names and validation messages have space.

| Purpose | Colour | Use |
| --- | --- | --- |
| Primary text | `#162340` | Page titles, exercise names, values |
| Supporting text | `#50607A` | Dates, minutes and instructions |
| Main action | `#314ED1` | Primary buttons, active navigation, plan progress |
| Confirmation | `#087565` | Matched and completed states, paired with text or a check |
| Attention | `#92420C` on `#FFF1DA` | Missing skills and unscheduled work |
| Error | `#A12325` | Instructions for correcting an invalid field |
| Surfaces | `#F6F8FC`, `#FFFFFF`, `#DFE5EF` | Background, panels and dividers |

Use DM Sans regular (400) for explanations and bold (700) for labels, headings and actions, with a system sans-serif fallback. Body text starts at 16 px, supporting labels at 13–15 px, section titles at 18–22 px and page titles at 23–35 px depending on width. Use approximately 1.5 line spacing for paragraphs. Give panels 16–24 px of inner space and primary actions at least 44 px of height.

| Available width | Layout decision |
| --- | --- |
| Above 1,010 px | Fixed left navigation. Limit the content to 1,120 px. Place today's list and the two progress rings side by side. |
| 801–1,010 px | Move the five destinations to a bottom bar. Keep the two overview panels side by side while they fit. |
| 800 px or less | Stack today's exercises above the progress panel. Remove the illustration column from sign-in and registration. |
| 650 px or less | Stack minutes and deadline. Let skill labels wrap. Keep the calendar and primary controls usable without horizontal scrolling. |

Use a visible focus outline. Give each icon-only button a name that identifies its target, such as “Remove React”. Pair status colours with words and icons. A dialog should receive focus when opened, keep keyboard focus inside it and return focus on dismissal. Keep its title and actions visible when the body scrolls. Reserve space for the bottom bar so the last control can scroll above it.

## 6. States and recovery for implementation

| Situation | Interface response |
| --- | --- |
| Loading a workspace | Show a loading message and preserve panel positions. Wait for data before displaying counts. |
| Invalid date or budget | Identify the field. Ask for today or later and 1–1,440 whole minutes. Retain the last saved goal. |
| Unconfirmed job or conflicting categories | Keep the previous comparison. Ask for one category per skill and allow manual additions. |
| No suggestions | Offer the manual field and let the student review the original text. |
| Skills or job changed | Refresh coverage and flag the plan for review. Keep the approved plan until the student confirms a replacement. |
| Deadline has passed | Show saved progress. Ask for a new date before scheduling. |
| Prerequisite loop | Name the blocked exercises and leave the approved plan available. |
| Save failed | Keep the draft, say that changes were not saved and offer **Retry**. |
| Someone confirmed a newer version in another tab | Show “Your plan changed in another tab. Review the latest plan.” Fetch fresh data and request a new preview. |
| Session ended | Clear private data from the screen and return to sign-in. |

### Handoff to React and Spring Boot

The route names above describe pages. The following requests belong to the proposed API under `/api`. A **draft** is an edit the student can still discard. An **approved plan** is the last version they confirmed.

| React area | Source of data and saving behaviour |
| --- | --- |
| Account | `POST /accounts` for registration. `POST`, `GET` and `DELETE /session` for sign-in, restoration and sign-out. |
| Profile | `GET` and `PUT /me/profile` for skills and education. Use `/me/goal` for the initial study window. Route changes to a planned window through the preview. |
| Target job | `POST /me/job/suggestions` returns draft suggestions. `PUT /me/job` confirms the reviewed requirements and description together. |
| Skill gaps | `GET /me/skill-gap` supplies the three lists and coverage. Refresh after a profile save or job confirmation. |
| Study plan | `GET /me/plan` loads the approved schedule. `POST /me/plan/preview` calculates a proposal. `PUT /me/plan` confirms it against the versions used for that proposal. |
| Exercise | `PUT /me/plan/tasks/{taskId}/completion` records completion once. Refresh progress after success. |

Keep draft fields in React component state. Ignore late replies to older preview requests. Spring Boot owns the matching rules, scheduling, permission checks and writes to MySQL. The preview and final confirmation should use the same planning rules.

## 7. Review status

The standalone HTML demonstrates the proposed screens using a small local skill list, five sample exercises and a fixed calendar. Its JavaScript simulates interactions in memory. The embedded font and icon licence notices cover DM Sans and Lucide. No external services are needed.

**Checked in Chromium.** The desktop and phone walkthroughs at 1,280 and 375 px covered starting with an empty profile, reviewing requirements, skill aliases, conflicting categories, task completion, previewing, cancelling, confirming and deferring. Additional layout checks used 320, 390, 768, 1,024 and 1,440 px. Keyboard checks included opening an exercise, completing it and dismissing a dialog.

**Still to verify in the application.** Real accounts, session expiry, persistence after reload, retries, concurrent saves, catalogue cycles, server performance, screen-reader behaviour, Safari and physical phones need separate tests. The design review does not establish those results. Use the SRS acceptance criteria for release testing.

**Review question.** A student completes the React exercise but has never added React to their profile. Which number changes, and why? If the screen makes the answer clear, the two progress measures are doing their job.
