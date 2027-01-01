# SkillBridge AI

SkillBridge AI helps students turn a software job description into a daily interview preparation plan. It compares the role's requirements with a student's skills, suggests what to practise next and shows what still fits after a missed study day.

**Current stage · Personalized overview.** [Create an account](frontend/README.md#register-a-student) and [sign in](frontend/README.md#sign-in-and-sign-out) to [edit education and skills](frontend/README.md#edit-a-student-profile) and [save a study goal](frontend/README.md#save-a-study-goal). Spring Boot saves each separately in MySQL. My profile shows how much study time is available through the deadline. On **Target job**, [review skills from a job description](frontend/README.md#review-a-target-job) and classify each skill as required or preferred. Choose **Confirm requirements** to save one posting and its reviewed list to your account. Unconfirmed edits clear on reload or sign-out. Open [Skill gaps](frontend/README.md#compare-your-skills) to see which required skills match your saved profile, which are missing and which are preferred. Open [Study plan](frontend/README.md#use-your-study-plan) to preview daily exercises, confirm a schedule and track completed work.

On [Overview](frontend/README.md#check-your-overview), open today's exercises and see how much study time remains. Plan progress counts completed exercises. Skill coverage compares your saved skills with the required skills in your confirmed job. These percentages can differ. Guests can still explore the sample internship.

The backend now has a [versioned exercise catalogue](docs/SkillBridge-AI-Backend-Setup.md#exercise-catalogue) with 27 exercises across 25 skills. The selection rules turn missing required skills into an ordered list of practice tasks and identify gaps without exercises. The [Java scheduler](docs/SkillBridge-AI-Backend-Setup.md#study-plan-scheduling) fits whole exercises into local study days, explains what cannot fit and recalculates pending work after a missed day. A [planning service](docs/SkillBridge-AI-Backend-Setup.md#saved-study-plans) stores approved schedules in MySQL and keeps completed work through revisions. Use the [study plan API](docs/SkillBridge-AI-Backend-Setup.md#study-plan-api) to review a proposal, approve it and record completed exercises.

| Student task | API |
| --- | --- |
| Read or edit education and skills | [`GET` and `PUT /api/me/profile`](docs/SkillBridge-AI-Backend-Setup.md#student-profile-api) |
| Set a target role, deadline, daily minutes and time zone | [`GET` and `PUT /api/me/goal`](docs/SkillBridge-AI-Backend-Setup.md#study-goal-api) |
| Suggest skills from a job description | [`POST /api/me/job/suggestions`](docs/SkillBridge-AI-Backend-Setup.md#job-skill-suggestions) |
| Confirm or retrieve the reviewed posting | [`GET` and `PUT /api/me/job`](docs/SkillBridge-AI-Backend-Setup.md#confirmed-job-api) |
| Compare saved skills with the confirmed job | [`GET /api/me/skill-gap`](docs/SkillBridge-AI-Backend-Setup.md#skill-gap-api) |
| Read or approve a plan | [`GET` and `PUT /api/me/plan`](docs/SkillBridge-AI-Backend-Setup.md#study-plan-api) |
| Preview a schedule or revise it after a missed day | [`POST /api/me/plan/preview`](docs/SkillBridge-AI-Backend-Setup.md#study-plan-api) |
| Mark an exercise complete | [`PUT /api/me/plan/tasks/{taskId}/completion`](docs/SkillBridge-AI-Backend-Setup.md#study-plan-api) |

Fetch [a CSRF token](docs/SkillBridge-AI-Backend-Setup.md#browser-security) before the first write and refresh it after login and logout. The profile, study goal and confirmed job have independent revisions so that an older tab cannot overwrite a newer save.

[Run the guest workspace](frontend/README.md) to explore a sample internship, study plan and skill gaps. Open **My profile** to try a weekly time budget and copy your goal. The draft survives navigation in the same tab and clears on reload or a change of student. The guest workspace works without the backend. Registration, sign-in, saved profiles, saved goals, personal jobs and comparisons require Spring Boot and MySQL. Before starting the updated backend on an existing database, follow the upgrade steps for [V2](docs/SkillBridge-AI-Backend-Setup.md#upgrade-a-v2-installation) or [V1](docs/SkillBridge-AI-Backend-Setup.md#upgrade-a-v1-installation). To verify the connection to Spring Boot, [check the API locally](frontend/README.md#check-the-api-connection). The separate HTML prototype below demonstrates the proposed editing and scheduling flows.

![Desktop overview and phone study plan for a Java full-stack internship, showing two completed exercises and three matched skills](docs/design/SkillBridge-AI-Workspace.png)

## Try the prototype

Download the [standalone HTML file](docs/design/SkillBridge-AI-UI-Prototype.html) and open it in your browser. If you have a local copy of the repository, open the file directly from `docs/design/`. No installation, account or API key is needed. Reloading resets the demo.

1. **Complete an exercise.** Open **Handle an unknown skill** and select **Mark complete**. Progress rises from 2 of 5 exercises to 3 of 5. Skill coverage stays at 3 of 6 because only the student can add skills to their profile.
2. **Update the profile.** Add `React.js` in **My profile**, save and open **Skill gaps**. The job lists React, so the alias counts as a match. Coverage rises to 4 of 6 (67%).
3. **Miss a day.** Reload and choose **Try a missed day**. On a phone, open **Demo** first. Three hours of practice remain, but only two hours fit. Preview a 180-minute limit, then cancel to keep the original schedule.

Coverage measures overlap with confirmed required skills. Preferred skills appear separately. The percentage says nothing about proficiency or hiring odds.

## Build and test

[SkillBridge CI](.github/workflows/ci.yml) runs two checks in parallel on pull requests targeting `main` and on pushes to `main`. Open **Checks** on the pull request to see the results.

- **Backend (Java 21)** runs Maven verification and packages the Spring Boot JAR. Testcontainers starts disposable MySQL databases on the runner.
- **Frontend (Node 24)** installs locked dependencies with `npm ci`, runs Vitest with one worker and builds the production bundle.

After the workflow reaches `main`, you can also start it from **Actions → SkillBridge CI → Run workflow**. Both jobs skip if the repository stops being public. The workflow uses standard Ubuntu runners and does not deploy the app or upload build artifacts.

### Run the backend tests locally

Use JDK 21 and a running Docker engine. The database tests use disposable MySQL 8.4 containers. You can run the suite without setting up a development database or providing passwords. If you use Colima on macOS, [configure your terminal](docs/SkillBridge-AI-Backend-Setup.md#colima-on-macos) first.

From the repository root, run the following commands. The Maven Wrapper downloads Maven and dependencies on first use.

```sh
cd backend
./mvnw -v
./mvnw -ntp clean verify
```

On Windows PowerShell, use `.\mvnw.cmd` in place of `./mvnw`. The [automated tests](docs/SkillBridge-AI-Backend-Setup.md#what-the-tests-cover) cover application startup, the health endpoint, Flyway migrations, MySQL constraints and persistence. They check session ID rotation, logout, CSRF tokens across sessions, registration responses, password hashing, concurrent registration with the same email, transaction rollback, skill aliases, competing profile and goal saves, student isolation, local deadlines, concurrent plan approvals and completion retries.

## Run the backend locally

The `dev` profile expects MySQL 8.4 at `127.0.0.1:3307`. Follow the [local setup guide](docs/SkillBridge-AI-Backend-Setup.md#run-the-development-api) to configure separate application and migration accounts and start the server.

In a second terminal, check [the health endpoint](http://127.0.0.1:8080/api/health).

```sh
curl -i http://127.0.0.1:8080/api/health
```

Expect HTTP 200 with this response body.

```json
{"application":"SkillBridge AI","status":"UP"}
```

`UP` means the API can respond to a request. This endpoint does not check MySQL. Unlisted paths such as `GET /` return 404. Press **Ctrl+C** in the server terminal to stop it.

## First release scope

The [release verification report](docs/SkillBridge-AI-Release-Verification.md) covers the 14 acceptance scenarios, six quality checks, automated test results, Safari walkthrough and known limitations.

| Milestone | What a student can do |
| --- | --- |
| V1 · Profile | Sign in and return to saved skills, a target role, a deadline and a daily study budget. |
| V2 · Comparison | Paste one job description, correct suggested skills and confirm which are required or preferred. Compare them with saved skills. |
| V3 · Study plan | Schedule prerequisites first, track completed work and approve a revised plan after missing a session. |

The first release uses a reviewed skill catalogue and scheduling rules that work without a paid AI service. Résumé analysis and AI mock interviews are later goals.

## Technical design

The backend uses Java 21, Spring Boot, Spring Security, Spring Data JPA and Hibernate. [Flyway V1](backend/src/main/resources/db/migration/V1__create_student_tables.sql) creates the student tables and [Flyway V2](backend/src/main/resources/db/migration/V2__create_confirmed_jobs.sql) adds the confirmed job and its skills. [Flyway V3](backend/src/main/resources/db/migration/V3__create_study_plans.sql) stores approved plans, task placements, gaps without exercises and completion records. The frontend uses React 19, Vite and a [Tailwind CSS theme](frontend/README.md#design-system).

| Design question | Read more |
| --- | --- |
| Who is this for, and what counts as success? | [Project brief](docs/SkillBridge-AI-Project-Brief.md) |
| How will the workflows be tested? | [Requirements and acceptance criteria](docs/SkillBridge-AI-SRS.md) |
| How do the screens behave? | [Interface walkthrough](docs/design/SkillBridge-AI-UI-UX-Design.md) |
| Which module owns each decision? | [System architecture](docs/SkillBridge-AI-System-Architecture.md) |
| How does rescheduling preserve completed work? | [Database design](docs/SkillBridge-AI-Database-Design.md) · [Entity–relationship diagram](docs/SkillBridge-AI-ER-Diagram.png) |
