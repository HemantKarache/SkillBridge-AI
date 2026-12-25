# SkillBridge AI — Software Requirements Specification

**Draft 0.1 · 24 December 2026 · First usable release (V1–V3)**

A student preparing for a software internship can compare a job description with their skills, choose what to practise today and see what still fits after a missed session.

This specification turns the SkillBridge AI project brief into observable behaviour. Each acceptance criterion describes a future test. Implementation and testing are pending.

## 1. Scope and access

| User | Allowed actions |
| --- | --- |
| Visitor | Register or sign in. |
| Signed-in student | Manage their own profile, review one target job at a time, compare skills, and create and update their own study plan. |

Two students can use the application independently. Neither can see or change the other's data. The first release needs no recruiter or administrator account.

| Milestone | What the student can demonstrate |
| --- | --- |
| V1 · Profile | Sign in, save a goal and skills, then sign out and return to the same profile. |
| V2 · Comparison | Correct the skills suggested from a job description and explain every item in the comparison. |
| V3 · Study plan | Follow a daily plan, record progress and recover from a missed study day. |

PDF extraction, assessments, mock interviews, multi-job ranking and performance analytics are later work. The first release must support the complete workflow without a paid AI service. It excludes recruiter screening, automatic job applications and hiring predictions.

## 2. User stories and functional requirements

A **user story** explains why a student needs a feature. A **functional requirement** describes what the application must do. The IDs connect each story to the acceptance criteria in section 5.

### V1 · Return to a saved profile

**US-01** As a student, I want to return to my private workspace so I can continue preparing on another day.

- **FR-01** Allow registration with an email and password. Reject duplicate email addresses after trimming spaces and ignoring case. An unsuccessful registration must leave the original account unchanged.
- **FR-02** Allow sign-in and sign-out. Require an active session for protected actions. After sign-out, invalidate that session and return to sign-in.

**US-02** As a student, I want to record what I already know and how much time I have so the plan fits my situation.

- **FR-03** Save a target role, last available study date and daily study time. Allow an optional education summary. Show the saved values when the student returns. Preview the effect of date or time changes on an existing plan before applying them. Identify invalid fields before replacing any saved values.
- **FR-04** Allow students to add, rename and remove their own skills. Combine equivalent entries and let students start with an empty skill list.

### V2 · Understand the gap

**US-03** As a student, I want to correct the skills found in a job description so my comparison reflects what the employer actually asks for.

- **FR-05** Accept a nonblank pasted job description and save the confirmed requirements with it. Suggest skills from a maintained list of names and aliases. Let students add missing skills manually, including skills outside the list.
- **FR-06** Let the student remove incorrect suggestions and classify each retained skill as required or preferred. Require confirmation before using a new or edited list for scoring. An unconfirmed edit must leave the last confirmed comparison intact.

**US-04** As a student, I want to see which requirements my profile covers so I can decide where to focus.

- **FR-07** Show matched required skills, required skills missing from the profile and preferred skills in separate groups. Show the matched count, total required count and coverage percentage when defined.
- **FR-08** Recalculate the comparison when the student saves a profile skill change or confirms revised requirements. Flag a plan based on earlier inputs and offer to regenerate it.

### V3 · Decide what to practise

**US-05** As a student, I want a sequence of exercises that fits my time and explains why each exercise comes next.

- **FR-09** Select exercises for missing required skills and their unmet prerequisites. Show the skill, reason, estimated minutes and a concrete completion check for every exercise.
- **FR-10** Show today's tasks first, followed by the remaining days. For each day show scheduled minutes and available minutes. Show unscheduled tasks and gaps without exercises separately, with a reason for each.
- **FR-11** Let the student mark a task complete and see completed and total task counts. Save the completion once, even if the same update arrives twice. Only an explicit profile edit can add a skill.

**US-06** As a student, I want to recover from missed work without losing what I finished.

- **FR-12** On opening a plan with unfinished tasks from past days, automatically calculate a revised schedule. Offer the same calculation on request. Show what moves and what cannot fit. Apply the revision only when the student confirms it.
- **FR-13** Let the student change the daily budget, move the deadline or defer an exercise. Recalculate the preview after each change. Cancelling keeps the saved plan and settings intact.

## 3. Business rules

### Skill matching

- **BR-01 · Identity.** Trim outer spaces and ignore case. Map documented aliases such as `React.js` and `React` to one skill. Match full names. Knowing JavaScript alone does not count as knowing Java. Keep unrecognised names available for manual matching.
- **BR-02 · Classification.** Count each distinct skill once. If a skill appears in both groups, ask the student to choose one category before confirming.
- **BR-03 · Coverage.** Divide the number of matched required skills by the number of distinct confirmed required skills, multiply by 100 and round to the nearest whole percent. Exclude preferred skills and extra profile skills. With zero required skills, show a review prompt and omit the percentage. With at least one required skill and an empty profile, show 0%. Coverage describes self-reported overlap. It cannot establish proficiency or predict selection.

### Planning and progress

- **BR-04 · Study window.** Count today through the deadline, inclusive, using the student's local calendar. Apply the same limit to each remaining day. Accept a nonblank role, a deadline of today or later and a daily limit of 1 to 1,440 whole minutes. If a saved deadline has passed, retain progress and ask for a new date before scheduling.
- **BR-05 · Dependencies.** Include each exercise once, even when several gaps share a prerequisite. Place prerequisite exercises before their dependants. If a dependency loop prevents planning, identify the blocked exercises and keep the saved plan intact.
- **BR-06 · Capacity.** Schedule whole exercises in the earliest day they fit, respecting prerequisite order. For equally eligible exercises use their published catalogue order. An exercise longer than the daily limit stays unscheduled. Explain when a prerequisite blocks another task. Never silently extend the deadline or the study limit.
- **BR-07 · Replanning.** Preserve completed exercises and subtract time already spent on completed tasks today from today's budget, using their estimates. Treat a day with no time left as full. Move only pending work to today or later. Deferred tasks remain visible and incomplete. Keep any dependants blocked until their prerequisites are satisfied.
- **BR-08 · Empty results.** If all required skills match, show the result without creating artificial gaps. If a missing skill has no exercise in the catalogue, keep it visible as a gap. Never count it as completed.

## 4. Non-functional requirements

| ID | Quality | How to verify it |
| --- | --- | --- |
| NFR-01 | Privacy | With two test accounts, attempt to read and update the other student's data through the API. Both actions must fail and the saved data must stay unchanged. |
| NFR-02 | Credential handling | Inspect test account storage, API responses and application logs. Store passwords only as salted hashes. Exclude passwords and hashes from responses and logs. |
| NFR-03 | Reliability | After a successful save, reload and sign in again. The same data must return. A failed save must leave the last saved version intact and offer a retry. |
| NFR-04 | Usability | At widths of 375 and 1,280 pixels, finish the main workflow without horizontal page scrolling. All controls must have labels and work by keyboard with visible focus. |
| NFR-05 | Response time | In a local production build with 50 profile skills, 50 job skills and 100 exercises, at least 19 of 20 measured runs must show a plan preview within two seconds of requesting it. Record the test machine and browser. |
| NFR-06 | Reproducibility | With identical inputs, catalogue, progress and local date, repeated calculations must produce the same coverage, task order and list of unscheduled work. |

## 5. Acceptance criteria

Each row gives a starting condition, an action and an expected result. The examples use fictional student data.

| ID | Requirements | Given and when | Expected result |
| --- | --- | --- | --- |
| AC-01 | FR-01, FR-02 | Register, save a profile, then try registering the same email in uppercase. | The second registration fails. The original credentials and profile still work. |
| AC-02 | FR-02 | Try an incorrect password, then sign in correctly, sign out and request the profile with the old session. | The first and last attempts return no private data. Only the correct sign-in opens the profile. |
| AC-03 | FR-03, FR-04 | Save an education summary, a role, a future deadline, 120 minutes and two skills. Rename one skill, remove the other and sign in again. | The education summary, goal and one renamed skill return. |
| AC-04 | FR-03 | Try saving a past date or zero minutes. | The form identifies each invalid field. The previously saved goal stays unchanged. |
| AC-05 | FR-05, FR-06 | Paste a description, remove an incorrect suggestion and add an unknown skill manually. Put React and React.js in different categories. | Confirmation waits for one category. Once resolved, React counts once, the manual skill remains and the removed suggestion stays out. |
| AC-06 | FR-06, FR-07 | A profile lists JavaScript and React.js. Confirm Java and React as required and Git as preferred. | React matches. Java is missing. Git is separate. Coverage is 1 of 2, or 50%. |
| AC-07 | FR-07 | Confirm only preferred skills, then add one required skill against an empty profile. | First show a review prompt without a score. After confirmation show 0 of 1, or 0%. |
| AC-08 | FR-07, FR-08 | Start from the example in section 6, generate a plan, then add React to the profile. | Coverage becomes 4 of 6, or 67%. The existing plan is marked for review before replacement. |
| AC-09 | FR-09, FR-10 | Two exercises depend on the same introductory task. Generate a plan with enough time. | The introductory task appears once, before both exercises. Every task has a reason, duration and completion check. |
| AC-10 | FR-09, FR-10 | Try a circular dependency, then try a separate case with an unknown skill and a 90-minute exercise under a 60-minute daily limit. | The loop leaves the saved plan intact. The separate case shows which skill lacks an exercise and which exercise exceeds the limit. |
| AC-11 | FR-11 | Mark one of five tasks complete twice and reload. | Progress reads 1 of 5. The profile skills and coverage stay unchanged. |
| AC-12 | FR-12, FR-13 | Complete day 1 in section 6, miss day 2 and open the plan on day 3. Cancel the first preview. | The preview shows one hour that cannot fit. Cancelling preserves the original plan, deadline, limit and two completions. |
| AC-13 | FR-12, FR-13 | Reopen that preview, raise the daily limit to 180 minutes and confirm. | All three remaining exercises fit on day 3. Reloading shows the approved plan and the two earlier completions. |
| AC-14 | FR-08, FR-10 | Add every remaining required skill to the profile and regenerate. | Coverage reaches 100%. The application reports no missing required skills and creates no new exercises. |

## 6. Reference scenario for the first demo

**Goal** — Prepare for a Java full-stack internship in three days, with 120 minutes available per day.

| Input | Skills |
| --- | --- |
| Student profile | Java, SQL, Git, JavaScript |
| Required | Java, SQL, Git, REST APIs, Spring Boot, React |
| Preferred | Docker |

The student matches Java, SQL and Git. REST APIs, Spring Boot and React are missing from the profile. Required skill coverage is **3 of 6 (50%)**.

The sample catalogue below uses five 60-minute exercises in the listed order. The practice sequence builds a small skill list from the API through to the screen.

| Day | Exercise | Why it comes next | Completion check |
| --- | --- | --- | --- |
| 1 | A · Review HTTP and REST | Understand the request before building the endpoint. | Explain the request method, response body and status code. |
| 1 | B · Build a Spring Boot endpoint | Use the request described in A. | A GET request returns a JSON list of skills. |
| 2 | C · Handle an unknown skill | Extend the endpoint from B. | An unknown skill returns HTTP 404. |
| 2 | D · Display skills in React | Use the successful response from B. | The page displays the returned list. |
| 3 | E · Handle an error in React | Use the error from C and the page from D. | The page shows a useful error and a working retry button. |

**If day 2 is missed**, A and B stay complete. C, D and E require 180 minutes. The last day has 120 minutes, so the preview schedules C and D and flags E as 60 minutes over budget. The student decides whether to increase the limit, extend the deadline or defer E. Task progress is **2 of 5 (40%)**. Skill coverage remains **3 of 6 (50%)** until the student edits their profile or confirms different requirements.

## 7. Decisions to review before implementation

The project brief sets the scope. These design choices are proposals for review.

1. Allow an optional education summary and keep it out of the skill comparison.
2. Use local calendar days, one daily time limit and whole exercises. Splitting a long exercise across days is a possible later enhancement.
3. Calculate revised plans automatically and ask before replacing a saved schedule. Resolve equal priorities using catalogue order.
4. Start with the rounding rule and performance target above. The performance target still needs measurement.

The release is ready for review when the three milestones can be demonstrated, all acceptance criteria have recorded results and the quality checks in section 4 have been run. Record any failures and remaining limitations.
