# SkillBridge AI — System architecture

**Design draft 0.1 · 24 December 2026 · V1–V3**

A student has three hours of practice left and only two hours before the deadline. Which exercises fit? What happens if the student closes the preview? This design keeps those decisions separate. The server calculates a possible schedule. The student chooses whether to save it.

The project brief defines the problem. The Software Requirements Specification (SRS) defines the expected behaviour. This document proposes how to build it. The diagrams, routes and examples describe a planned system.

## 1. What runs where

The first release uses a React application, one Java Spring Boot application and one MySQL database. The backend is a **modular monolith**. Each feature has its own Java package and a small set of operations other packages can call. All packages run in one process and deploy together.

```mermaid
flowchart TD
    UI["React in the browser"] <-->|"HTTP and JSON"| API["Spring Boot web API"]
    API --> Services["Feature services"]
    Services --> Rules["Matching and scheduling"]
    Services --> Data["JPA and Hibernate"]
    Rules --> Catalogue["Skills and exercises"]
    Data <-->|"SQL"| DB[("MySQL")]
```

| Location | Responsibility | Example |
| --- | --- | --- |
| Browser | Display results and keep unfinished edits local. | Show how increasing the daily limit affects day 3. |
| Spring Boot | Identify the student, enforce rules and coordinate saves. | Check prerequisites and recalculate available time. |
| MySQL | Preserve confirmed data across sessions. | Keep the approved schedule and completed exercises. |

A single backend lets a student approve a deadline change and its new schedule in one database transaction. If either write fails, both roll back. The trade-off is that a scheduling change requires releasing the backend as a whole. For one developer and one browser client, this keeps local setup manageable.

## 2. Who owns each decision

A **module** groups one area of the product. A **layer** describes a job inside a module, such as handling HTTP or saving data. Start with the feature packages below. Add classes as their workflows arrive.

| Java package | Owns | First needed |
| --- | --- | --- |
| `identity` | Registration, email uniqueness, sign-in, session checks and logout | V1 |
| `profile` | Optional education summary and the student's self-reported skills | V1 |
| `catalogue` | Skill names, aliases and, from V3, exercise IDs, order, durations, prerequisites and completion checks | V1 |
| `planning` | Target role, deadline, daily budget and local time zone. V3 adds scheduling, saved plans, deferrals and completions. | V1 |
| `jobs` | Suggestions from pasted text and one confirmed job with required and preferred skills | V2 |
| `comparison` | Matched, missing and preferred groups, counts and required skill coverage | V2 |

**Why the study goal belongs to planning.** The profile screen displays the student's role, deadline and daily minutes. Keeping these settings with the plan gives one service control over changes that might invalidate the schedule. A profile edit cannot silently change the time budget.

**How packages collaborate.** Planning asks comparison for the current gaps. Comparison reads the student's skills from profile and the confirmed requirements from jobs. Profile and jobs use the same catalogue to interpret skill names. These calls use Java methods within Spring Boot. Each module receives just the values it needs. Only the owning module accesses its repositories.

**What is saved.** MySQL holds accounts, profiles, goals, confirmed jobs, approved plans and completion records. The catalogue starts as reviewed, versioned application data. Calculate coverage from the latest confirmed inputs. Store the input versions used for each approved plan so the interface can flag an outdated plan without overwriting it.

## 3. Follow a skill comparison through the code

Suppose a student lists JavaScript and React.js. The confirmed job requires Java and React, with Git preferred. The React screen sends `GET /api/me/skill-gap`.

| Step | Proposed component | What happens |
| --- | --- | --- |
| 1 | Spring Security | Identify the student from the session. |
| 2 | `SkillGapController` | Translate the HTTP request into a call to the comparison service. |
| 3 | `ComparisonService` | Request the profile skills and the confirmed job from their owning modules. |
| 4 | Profile and job repositories | Use Spring Data JPA and Hibernate to load only this student's records from MySQL. |
| 5 | `SkillMatcher` | Apply the same name and alias rules to both lists, compare sets and calculate coverage. |
| 6 | Controller and React | Return a small JSON response. React displays the groups and the fraction beside the percentage. |

The response contains only the fields the screen needs. This is the **data transfer object** (DTO).

```json
{
  "matchedRequired": ["React"],
  "missingRequired": ["Java"],
  "preferred": ["Git"],
  "matchedCount": 1,
  "requiredCount": 2,
  "coveragePercent": 50
}
```

React.js maps to React. JavaScript and Java are different skills. Git stays outside the calculation. This makes the result explainable from the two lists.

Keep `SkillMatcher` independent of HTTP and MySQL. A unit test can pass it these lists directly. Database entities stay inside the backend.

## 4. Frontend structure and API boundaries

Use React 19 and Tailwind CSS for the screens. Keep form fields and previews in component state. Clear an old preview when inputs change and display only the latest response. Use Redux Toolkit's RTK Query for shared server data as multiple screens begin using it. Keep calculations in Java so every screen displays the same result.

| Proposed location under `frontend/src/` | Screen or responsibility |
| --- | --- |
| `app/` and `api/` | Navigation, session restoration, common API handling and a sign-in prompt when a session ends |
| `features/auth/` | Registration, sign-in and sign-out |
| `features/profile/` | Profile and skills, with a separate study goal form |
| `features/jobs/` | Pasted description, editable suggestions and confirmation |
| `features/comparison/` | Matched, missing and preferred skills, plus the coverage calculation |
| `features/planning/` | Today first, later days, progress, unscheduled work and a preview of changes |

The following routes are proposals for the future OpenAPI contract. The `/me` routes use the signed-in account. The browser never selects the owner.

| Request under `/api` | Effect |
| --- | --- |
| `POST /accounts` | Validate registration and reject duplicate email addresses after trimming and case normalisation. |
| `POST /session`, `GET /session`, `DELETE /session` | Sign in, restore the current session or invalidate it. |
| `GET /me/profile`, `PUT /me/profile` | Read or save education and skills, merging equivalent names. |
| `GET /me/goal`, `PUT /me/goal` | Read or save a valid goal. If time settings affect an existing plan, require the preview flow. |
| `POST /me/job/suggestions` | Suggest skills from nonblank text. Keep the confirmed job unchanged. |
| `GET /me/job`, `PUT /me/job` | Read or confirm the description and reviewed requirements together. |
| `GET /me/skill-gap` | Calculate coverage from saved profile skills and the confirmed job. |
| `GET /me/plan` | Return the approved plan, progress and any reasons to review it. |
| `POST /me/plan/preview` | Calculate an initial or revised plan with optional proposed changes. Save nothing. |
| `PUT /me/plan` | Confirm the proposed inputs against the versions used for the preview. |
| `PUT /me/plan/tasks/{taskId}/completion` | Record completion once, including when the same request is retried. |

After a skill save or job confirmation, React reloads the comparison and plan status. Keep unconfirmed job edits separate from the saved job. Discarding an edit leaves the confirmed comparison available. Clear the student's cached data at logout.

## 5. Rules the backend must enforce

### Matching skills (BR-01 to BR-03)

Trim outer spaces, ignore case and map documented aliases to a common name. Use a map for aliases and sets for distinct skills. Preserve manually added names outside the catalogue. Ask the student to resolve a skill listed as both required and preferred before confirmation.

Calculate **coverage** as the matched required count divided by the distinct required count, multiplied by 100 and rounded to the nearest whole percent. With zero required skills, return `null` and ask the student to review the requirements. With required skills and an empty profile, return 0%. This measures self-reported overlap. It says nothing about the probability of receiving an offer.

### Scheduling exercises (BR-04 to BR-08)

The planner takes missing required skills, the catalogue, the study window, a local date, deferrals and existing progress. It returns a proposed schedule, reasons for unscheduled tasks and a separate list of gaps with no available exercise.

1. **Select work.** With no confirmed required skills, ask for a review first. Otherwise, collect exercises for missing skills and their unmet prerequisites. Use stable exercise IDs to include a shared prerequisite once. Preserve completed work. If all required skills match, report that there are no gaps.
2. **Check the graph.** An arrow runs from a prerequisite to a dependent exercise. Use topological sorting to find a valid order. If a cycle prevents ordering, explain which exercises are blocked and retain the approved plan.
3. **Calculate capacity.** Use the student's calendar from today through the deadline, inclusive. Validate a nonblank role, a deadline of today or later and a whole daily limit from 1 to 1,440 minutes. Subtract today's completed estimates from today's limit, with a minimum of zero minutes remaining. If the saved deadline has passed, keep progress and request a new date.
4. **Place pending work.** Use catalogue order to break ties among ready tasks. Put each whole exercise in the earliest slot that fits after its prerequisites, including later on the same day. A deferred or unscheduled prerequisite blocks its dependants. Continue considering independent work.
5. **Explain the result.** Show available and scheduled minutes for each day and highlight moved tasks. Show each task's skill, reason, minutes and completion check. Distinguish a task longer than the daily limit from one that would fit on another day if the deadline allowed. Show deferred work as incomplete. This greedy rule is predictable and can leave unused time.

## 6. A student misses day 2

In the SRS internship example the profile lists Java, SQL, Git and JavaScript. Only Java, SQL and Git match required skills. REST APIs, Spring Boot and React are missing. Docker is preferred. The approved schedule has three days of 120 minutes each. Every exercise takes 60 minutes.

```mermaid
flowchart TD
    A["A · Review HTTP and REST"] --> B["B · Build a Spring endpoint"]
    B --> C["C · Return a 404"]
    B --> D["D · Show skills in React"]
    C --> E["E · Show the error in React"]
    D --> E
```

The original schedule is **A and B on day 1**, **C and D on day 2**, then **E on day 3**. E depends on the API error from C and the page from D. Both must come first.

| Day 3 decision after completing A and B | Day 3 proposal | Result |
| --- | --- | --- |
| Open the plan with the original limit | C and D use 120 of 120 minutes. | E needs 60 more minutes. The approved plan is unchanged. |
| Cancel | Discard the proposal. | The old dates, two completions and 120-minute limit remain. |
| Preview a 180-minute limit | C, D and E use 180 of 180 minutes. | The saved limit is still 120 minutes. |
| Confirm that preview | The approved day 3 schedule now contains C, D and E. | The saved limit becomes 180 minutes. A and B stay complete. |

**Progress is 2 of 5 exercises (40%). Coverage is 3 of 6 required skills (50%).** Recording a completion never adds a profile skill. If the student later adds React to the profile, coverage becomes 4 of 6 (67%) and the existing plan needs review.

### How a preview becomes an approved schedule

```mermaid
sequenceDiagram
    participant U as Student
    participant R as React
    participant P as Spring Boot
    participant M as MySQL
    U->>R: Open the plan on day 3
    R->>P: Request saved plan
    P->>M: Read plan and progress
    M-->>P: A and B complete
    P-->>R: Saved plan with missed work
    R->>P: Request preview automatically
    P->>M: Read current inputs and versions
    M-->>P: Student data and progress
    P-->>R: C and D fit, E needs 60 minutes
    alt Cancel
        U->>R: Close preview
        R-->>U: Show original schedule
    else Change and confirm
        U->>R: Try 180 minutes
        R->>P: Request revised preview
        P-->>R: All three fit, return preview details
        U->>R: Confirm
        R->>P: Submit proposed inputs and versions
        P->>M: Check versions and save if current
        M-->>P: Saved or conflict
        P-->>R: Approved plan or request a fresh preview
    end
```

**A preview can go out of date.** Imagine a second tab completes C before the first tab confirms. The first tab must never move C back into pending work.

1. **Preview.** Return the proposed settings and deferrals with the versions of the skills, confirmed job, goal, plan, progress and catalogue used for the calculation. Include the local date and time zone.
2. **Confirm.** Validate the proposal again. Recheck versions and the current local date. Recalculate using saved completions. Keep the checks and writes in a transaction that prevents a competing change between them.
3. **Conflict.** If inputs changed, return HTTP 409 and offer a fresh preview. Leave the saved plan and all completions intact.

## 7. Privacy and recovery

- **Session.** Serve the browser and API from the same origin. Use Spring Security with a server-side session, an HttpOnly session cookie and HTTPS with secure cookies in deployment. Request a fresh cross-site request forgery (CSRF) token on startup, after login and after logout. Include it in a header for POST, PUT and DELETE requests.
- **Ownership.** Use the account from the session in each private lookup and write. Check that a task belongs to the student's plan before recording completion. Return no private data when a session expires.
- **Credentials.** Use an adaptive, salted password encoder. Exclude passwords, hashes, session IDs and pasted descriptions from logs. Never return credentials in profile responses.
- **Failures.** Show field errors next to invalid inputs. Keep the student's edits available for correction. After a lost save response, fetch the saved state before retrying. Repeating the same completion must leave its original completion time and count intact.

Spring Security implementation references include [password storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html), [CSRF protection for browser applications](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html) and [logout](https://docs.spring.io/spring-security/reference/servlet/authentication/logout.html).

## 8. How to verify the design

Each row maps a planned check to the SRS. These are test targets. No application tests or performance measurements have run yet.

| Area | SRS coverage | Planned check |
| --- | --- | --- |
| Identity | FR-01 to FR-02 · AC-01 to AC-02 · NFR-01 to NFR-02 | Use two accounts to check isolation, duplicate email handling, protected requests after logout and credential handling. |
| Profile and goal | FR-03 to FR-04 · AC-03 to AC-04 · NFR-03 | Save, sign out and return. Invalid settings and failed writes must leave the original data intact. |
| Job and comparison | FR-05 to FR-08 · AC-05 to AC-08 | Test aliases, manual skills, conflicting categories, an empty profile, zero required skills and changes to confirmed inputs. |
| Planner | FR-09 to FR-10 · AC-09 to AC-10, AC-14 · NFR-06 | Fix the local date and repeat the calculation. Check order, shared prerequisites, cycles, missing exercises, oversized work and complete coverage. |
| Progress and revision | FR-11 to FR-13 · AC-11 to AC-13 · NFR-03 | Repeat a completion, cancel a preview, approve the revised limit and try confirming an outdated preview. |
| Screens | NFR-04 | Complete the workflow by keyboard at 375 px and 1,280 px. Check labels, focus and horizontal scrolling. |
| Preview time | NFR-05 | In a local production build, time 20 requests through to the visible result with 50 profile skills, 50 job skills and 100 exercises. Target at least 19 within two seconds. Record the machine and browser. |

Use JUnit for matching and scheduling, Mockito for service collaborators when needed, and Spring integration tests against MySQL for ownership and transaction behaviour. Use Vitest and React Testing Library for forms and previews. A browser test should repeat the day 3 scenario and reload the approved plan.

## 9. Decisions to revisit

- **Database design comes next.** Define the relationships, ownership rules, unique constraints and version checks that support these workflows. Decide how to retain completed work across catalogue revisions.
- **One backend instance is the starting point.** In-memory sessions would end on restart. Saved student work must survive. Revisit shared sessions if deployment requires more than one instance.
- **Future features stay separate.** Assessments, résumé parsing, interview feedback and multi-job ranking can use the existing module boundaries. The first three milestones work without a paid AI service, a cache or a background worker.
