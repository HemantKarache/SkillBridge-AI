# SkillBridge AI

**Project brief · Draft 0.1 · 24 December 2026**

A placement preparation tool that turns one job description into a study plan a student can follow and adjust.

## Problem statement

A final-year engineering student has a job description, a list of skills and an interview date. The job description names the technologies the employer expects, but it rarely tells the student which gaps to address first or how much practice will fit before the interview. When the student misses a session, they have to decide what to move, what to keep and what to leave out.

SkillBridge AI will help the student answer three questions. Which required skills are missing from my profile? What should I practise today, and why? If I lose a study day, what can I still finish?

## Who the first release serves

The primary user is a student preparing for an entry-level software development role. The first example is a Java full-stack internship. The student supplies the job description and confirms their own skills. A skill missing from a profile is a prompt for review. The student may already know it.

## Objectives and success measures

| Objective | How to check it |
| --- | --- |
| Explain every gap | Each confirmed required skill appears once as either matched or missing from the profile. Preferred skills appear separately. |
| Make the next step clear | Each practice task names the skill it addresses, explains why it comes next and gives a concrete way to check completion. |
| Respect the student's time | Each day stays within the student's available hours. Prerequisites come before the tasks that depend on them. |
| Recover from a missed session | Completed work stays complete. The revised plan shows any work that no longer fits before the deadline. |

## Minimum viable product

The first usable release covers one student preparing for one target job at a time. It combines three development milestones.

| Milestone | What the student can do |
| --- | --- |
| V1 · Profile | Register, sign in, record skills, choose a target role, set a deadline and enter daily study time. Save the profile and return to it later. |
| V2 · Skill comparison | Paste a job description, review suggested skills, correct omissions and mark each skill as required or preferred. See the matches and gaps. |
| V3 · Study plan | Generate a daily plan from a small collection of practice tasks with time estimates and prerequisites. Mark tasks complete and revise the remaining plan after missing a session. |

The first version of skill matching uses a list of recognised skills and aliases that the student can review. The comparison and scheduling features must work without a paid AI service.

## Worked example

A student has three days left and can study for two hours each day. Their profile lists Java, SQL, Git and JavaScript.

| Job requirements | Result |
| --- | --- |
| Java, SQL, Git | Matched |
| REST APIs, Spring Boot, React | Missing from the profile |
| Docker | Preferred, shown separately |

**Required skill coverage is 3 out of 6, or 50%.** Only distinct, confirmed required skills count. JavaScript is an extra profile skill and Docker is optional. If the student confirms no required skills, the app asks them to review the job description before showing a percentage.

Coverage describes overlap with self-reported skills. It cannot establish proficiency or predict the chance of getting hired.

### A possible practice plan

The estimates below cover short exercises. Completing an exercise records progress on that task. The student decides when to update their skill profile.

| Day | Practice | Time | Completion check |
| --- | --- | --- | --- |
| 1 | Review HTTP requests and responses, then create a Spring Boot endpoint. | 1 h + 1 h | A GET request returns a JSON list of skills. |
| 2 | Add an error response to the endpoint, then display the skill list in React. | 1 h + 1 h | An unknown skill returns 404 and the React page displays the list on success. |
| 3 | Add a visible error message to the React page and keep an hour free for revision. | 1 h + 1 h spare | The page explains a failed request and lets the student retry. |

**If the student misses day 2**, three hours of exercises remain and day 3 has two hours available. The revised plan keeps day 1 complete, schedules the two day 2 exercises and flags the one-hour React error-handling task as unfinished. The student can add an hour, move the deadline or defer the task. The app asks before changing the student's time budget or deadline.

## Planned later

- **Assessments and analytics** will add evidence of topic knowledge and track performance over time.
- **PDF resume analysis** will suggest profile skills for the student to confirm.
- **AI mock interviews** will use follow-up questions and feedback to support practice.
- **Comparing multiple jobs** will let students weigh different roles once single-job matching works reliably.

Recruiter screening, automatic job applications and salary or selection predictions are outside the project scope.
