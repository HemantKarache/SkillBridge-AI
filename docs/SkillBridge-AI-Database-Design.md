# SkillBridge AI — Database design

**Draft 0.1 · 24 December 2026 · MySQL 8.4 / InnoDB · V1–V3**

How can a student miss a day, change their schedule and still see everything they finished? The database keeps the **current schedule** in `plan_tasks` and the **record of work done** in `exercise_completions`. Approving a new schedule replaces the first set of rows while preserving the second.

This document describes the proposed data model for one student preparing for one target job at a time. It accompanies the project brief, software requirements specification (SRS) and system architecture. No database installation is needed to review it.

## 1. Read the model in three stages

| Stage | Tables added | What can now be saved |
| --- | --- | --- |
| V1 · Profile and goal | `accounts`, `profiles`, `profile_skills`, `study_goals` | Sign-in identity, education, skills and study time |
| V2 · Comparison | `target_jobs`, `job_skills` | The confirmed description and its required or preferred skills |
| V3 · Planning | `study_plans`, `plan_tasks`, `plan_gaps`, `exercise_completions` | The approved plan, tasks, gaps without exercises and completed work |

### Entity–relationship diagram

```mermaid
erDiagram
    accounts ||--o| profiles : has
    accounts ||--o| study_goals : sets
    accounts ||--o| target_jobs : confirms
    profiles ||--o{ profile_skills : lists
    profiles ||--o| study_plans : informs
    study_goals ||--o| study_plans : limits
    target_jobs ||--o| study_plans : guides
    target_jobs ||--o{ job_skills : specifies
    study_plans ||--o{ plan_gaps : flags
    study_plans ||--o{ plan_tasks : contains
    study_plans ||--o{ exercise_completions : retains
```

Read each line from the parent to the child. A circle and a bar mean **zero or one**. A circle and a fork mean **zero or many**. Every child in this diagram refers to exactly one row in each of its parent tables.

- A student may register before setting a goal or confirming a job. Registration creates the account and an empty profile together.
- One profile can list many skills. A new profile with zero skills is valid.
- A plan requires a profile, a goal and a confirmed job. All three parent rows must have the same `student_id`.
- A completed exercise stays attached to the student's stable plan record. Removing it from the current task list leaves the completion intact.

Every line uses `student_id`. The diagram shows the limits enforced by the keys. For example, the database allows up to one profile per account. The registration transaction ensures that each successful registration has one.

## 2. Why two students can both list Java

Consider these fictional rows in `profile_skills`. A **composite primary key** uses more than one column to identify a row.

| student_id | skill_key | entered_name | Result |
| --- | --- | --- | --- |
| 1 | java | Java | Student 1 adds Java. |
| 2 | java | Java | Student 2 can also add Java. |
| 1 | react | React.js | Student 1 adds a documented alias. |
| 1 | react | React | The application merges this with the preceding row. |

The database stores three rows after these four attempts. The key is `(student_id, skill_key)`. Making `student_id` unique on its own would limit a student to one skill. Making `skill_key` unique on its own would let only one student list Java. The pair prevents the exact duplicate.

**How the key is chosen.** Spring Boot trims outer spaces, applies locale-independent lowercase and resolves full-name aliases with the same catalogue for both profile and job inputs. React.js and React become `react`. JavaScript and Java stay distinct. A name outside the catalogue keeps its normalised full spelling as the key. Preserve the student's wording in `entered_name`. Reject blank or oversized input before writing. Never truncate a key.

**Where the catalogue lives.** The application ships a small versioned list of skills, aliases and exercises. The database stores each student's own skill entries. This lets students add a manual skill without publishing it to a shared dictionary. The database enforces uniqueness of the keys Spring provides. Spring owns their meaning.

**Why the job has a separate list.** A student's profile may omit React even when a job requires it. A profile entry records what the student claims. A job entry records what the employer asks for. On a job, `importance` is an attribute of the skill entry. If React and React.js appear in different categories, ask the student to pick one before confirmation.

## 3. Data dictionary

The following 10 tables contain 47 columns. PK means primary key, FK means foreign key and UQ means a unique constraint. Multiple PK labels in one table form a single combined key. Every column is required unless marked optional. The suffix `_rev` means revision number or catalogue release.

Use `utf8mb4` with `utf8mb4_0900_bin` for predictable comparisons of the keys created by the server. Use strict SQL mode and validate inputs before persistence. Column lengths are design proposals. The forms and API should report violations consistently.

### V1 · Profile and goal

#### `accounts`

One registered student.

| Column | MySQL type | Key or nullability | Purpose |
| --- | --- | --- | --- |
| `student_id` | `BIGINT` | PK | Generated once with `AUTO_INCREMENT`. |
| `email_key` | `VARCHAR(254)` | UQ | Trimmed, lowercased sign-in email. Unique across accounts. |
| `password_hash` | `VARCHAR(255)` | Required | Encoded, salted password hash. Never returned to the browser. |
| `created_at` | `DATETIME(6)` | Required | Registration time in UTC. |

#### `profiles`

One private profile, created alongside the account.

| Column | MySQL type | Key or nullability | Purpose |
| --- | --- | --- | --- |
| `student_id` | `BIGINT` | PK · FK to `accounts` | Same ID as the account. |
| `education` | `TEXT` | Optional | Optional student-entered summary. |
| `profile_rev` | `BIGINT` | Required | Increment after any profile change to detect competing edits. |
| `skill_rev` | `BIGINT` | Required | Increment only when the set of profile skill keys changes. |

#### `profile_skills`

One skill the student says they have.

| Column | MySQL type | Key or nullability | Purpose |
| --- | --- | --- | --- |
| `student_id` | `BIGINT` | PK · FK to `profiles` | Profile owner. |
| `skill_key` | `VARCHAR(200)` | PK | Canonical identity for matching, such as react. |
| `entered_name` | `VARCHAR(160)` | Required | Student's preferred spelling, such as React.js. |

#### `study_goals`

At most one current study goal per student.

| Column | MySQL type | Key or nullability | Purpose |
| --- | --- | --- | --- |
| `student_id` | `BIGINT` | PK · FK to `accounts` | Goal owner. |
| `target_role` | `VARCHAR(160)` | Required | Nonblank role the student is preparing for. |
| `deadline` | `DATE` | Required | Final study day, inclusive. |
| `daily_minutes` | `SMALLINT` | Required | Whole minutes per day, from 1 through 1,440. |
| `time_zone` | `VARCHAR(64)` | Required | Calendar zone, for example Asia/Kolkata. |
| `goal_rev` | `BIGINT` | Required | Version of the saved goal. |

### V2 · Confirmed job

#### `target_jobs`

The student's single confirmed job description.

| Column | MySQL type | Key or nullability | Purpose |
| --- | --- | --- | --- |
| `student_id` | `BIGINT` | PK · FK to `accounts` | Owner of the saved job. |
| `description` | `MEDIUMTEXT` | Required | Nonblank job posting as confirmed by the student. |
| `job_rev` | `BIGINT` | Required | Increment once when the description or confirmed skills change. |
| `confirmed_at` | `DATETIME(6)` | Required | Time of the latest confirmation in UTC. |

#### `job_skills`

One confirmed skill and its classification for the current job.

| Column | MySQL type | Key or nullability | Purpose |
| --- | --- | --- | --- |
| `student_id` | `BIGINT` | PK · FK to `target_jobs` | Identifies the student's confirmed job. |
| `skill_key` | `VARCHAR(200)` | PK | Uses the same matching rules as `profile_skills`. |
| `entered_name` | `VARCHAR(160)` | Required | Wording kept for this job, including manual additions. |
| `importance` | `VARCHAR(9)` | Required | Either `REQUIRED` or `PREFERRED`. |

### V3 · Approved plan and completed work

#### `study_plans`

One stable record for the latest approval, even when its current exercise list becomes empty.

| Column | MySQL type | Key or nullability | Purpose |
| --- | --- | --- | --- |
| `student_id` | `BIGINT` | PK · FK to `profiles`, `study_goals`, `target_jobs` | Must have a profile, goal and confirmed job under the same ID. |
| `plan_rev` | `BIGINT` | Required | Increments with each approval, starting at 1. |
| `progress_rev` | `BIGINT` | Required | Count of first-time completion writes, starting at 0. Retained across approvals. |
| `source_skill_rev` | `BIGINT` | Required | Profile skill version used for the approved plan. |
| `source_goal_rev` | `BIGINT` | Required | Goal version after applying any approved changes. |
| `source_job_rev` | `BIGINT` | Required | Job version used for the approved plan. |
| `catalogue_rev` | `VARCHAR(64)` | Required | Immutable catalogue release used to display these exercises. |
| `approved_at` | `DATETIME(6)` | Required | Approval time in UTC. |

#### `plan_tasks`

One distinct exercise in the approved plan, including completed and unscheduled work.

| Column | MySQL type | Key or nullability | Purpose |
| --- | --- | --- | --- |
| `student_id` | `BIGINT` | PK · FK to `study_plans` | Owner of the plan. |
| `exercise_key` | `VARCHAR(96)` | PK | Stable exercise ID from the application catalogue. |
| `why_selected` | `VARCHAR(500)` | Required | What gap or prerequisite this exercise addresses. |
| `scheduled_on` | `DATE` | Optional | Planned local date for a pending exercise. |
| `day_position` | `SMALLINT` | Optional | Positive sequence number within that day. |
| `hold_reason` | `VARCHAR(16)` | Optional | One of `DEFERRED`, `TOO_LONG`, `NO_TIME` or `BLOCKED`. |

#### `plan_gaps`

One missing required skill with no matching exercise at approval time.

| Column | MySQL type | Key or nullability | Purpose |
| --- | --- | --- | --- |
| `student_id` | `BIGINT` | PK · FK to `study_plans` | Owner of the approved plan. |
| `skill_key` | `VARCHAR(200)` | PK | Missing skill at approval time. |
| `label_at_approval` | `VARCHAR(160)` | Required | Saved wording so an older plan can still explain this gap. |

#### `exercise_completions`

The first completion of an exercise by a given student, including work from earlier plans.

| Column | MySQL type | Key or nullability | Purpose |
| --- | --- | --- | --- |
| `student_id` | `BIGINT` | PK · FK to `study_plans` | References the stable plan record, independent of its current task list. |
| `exercise_key` | `VARCHAR(96)` | PK | Exercise that was completed. |
| `catalogue_rev` | `VARCHAR(64)` | Required | Catalogue release used at completion. |
| `completed_at` | `DATETIME(6)` | Required | Original completion time in UTC, preserved on retry. |
| `minutes_used` | `INT` | Required | Estimated minutes at completion, preserved if the estimate changes. |

## 4. What the database and services enforce

| Decision | MySQL constraint | Spring Boot responsibility |
| --- | --- | --- |
| Registration | Unique `accounts.email_key` | Trim and lowercase the email before lookup or insert. Create account and profile together. Return a duplicate error without updating an existing account. |
| Ownership | Every FK uses the same `student_id` as its parent. | Take the ID from the signed-in session and scope every private read and write to it. A foreign key cannot decide who may read a row. |
| Goal | Nonblank role after trimming spaces. Daily minutes from 1 through 1,440. | Reject whitespace-only values, fractions, invalid zones and new deadlines earlier than the student's local today. A previously valid goal may expire without losing its data. Require a new date before rescheduling. |
| Job | One job per student, one classification per skill, two allowed classifications. | Validate the description. Keep unconfirmed edits in the browser. Save the description, replacement skills and job revision together. |
| Task placement | A scheduled task has a date and positive position with no hold reason. Otherwise both slot fields must be empty. | Verify prerequisites, exercise IDs, dates and daily totals. Ensure a task without a slot or hold reason has a matching completion. |
| Progress | At most one completion per student and exercise. Estimated minutes are positive. | Credit only a task in the student's plan. Ignore a repeated completion and retain its original timestamp, minutes and revision. |
| Plan inputs | The plan must reference the student's profile, goal and job. | Recheck the input versions at approval and reject an outdated preview. |

Foreign keys use restrictive deletion. A parent cannot disappear while dependent rows exist. Replace job skills and current plan items inside their owner's transaction. Keep the job and plan parent rows stable. Account deletion and historical schedule browsing are outside this release.

### Task states

| Display state | Scheduled date and position | Hold reason | Matching completion |
| --- | --- | --- | --- |
| Scheduled | Both present | Empty | No |
| Deferred by student | Both empty | `DEFERRED` | No |
| Longer than the daily budget | Both empty | `TOO_LONG` | No |
| Cannot fit by the deadline | Both empty | `NO_TIME` | No |
| Depends on unfinished work that cannot be placed | Both empty | `BLOCKED` | No |
| Complete | Both empty | Empty | Yes |

A gap with no exercise belongs in `plan_gaps`. It has no task ID and contributes nothing to the task count. A deferred exercise stays in the plan and counts as unfinished.

### How normalisation helps

- **1NF.** Each skill gets its own row. The API never has to parse a comma-separated list of skills.
- **2NF.** In `job_skills`, the classification depends on the job and skill together. The posting text depends only on the job and belongs in `target_jobs`.
- **3NF.** Imagine adding a time zone description to each goal. The zone ID already determines its description. Keep the ID in the goal and look up the description using that ID. This avoids a dependency through another non-key field.

The label in `plan_gaps` and the minutes in `exercise_completions` preserve what was true at a particular time.

### Which values are calculated

- **Coverage.** Divide matched required skills by distinct required skills. Round the percentage to the nearest integer. With no required skills, show a review prompt and no score. An empty profile with required skills scores 0%.
- **Progress.** Start with the current `plan_tasks`. Match completions on **both** student ID and exercise key. Count matched tasks over total tasks. If there are no tasks, show the reason instead of a percentage. Older completions outside the current plan remain available for future credit.
- **Availability today.** Compute the UTC instants for the start of the student's local day and the next local day. Sum completion estimates in that half-open interval, including exercises removed from the current schedule. Subtract the sum from the daily limit and stop at zero. Future days get the full limit.

A completed task does not add a profile skill. Keep coverage and progress separate. For example, completing two of five exercises gives 40% progress while matching three of six required skills still gives 50% coverage.

## 5. Indexes and a worked query

| Key or index | Columns in order | Access pattern |
| --- | --- | --- |
| Account, profile, goal, job and plan primary keys | `student_id` | Read one student's record. |
| `uq_account_email` | `email_key` | Locate an account and prevent duplicate registration. |
| Profile skill, job skill and gap primary keys | `student_id, skill_key` | List the student's skills or look up one exact match. |
| Task and completion primary keys | `student_id, exercise_key` | Find one task and record its first completion. |
| `uq_plan_slot` | `student_id, scheduled_on, day_position` | Order the day's tasks and prevent two tasks sharing one slot. Rows with empty slots can coexist. |
| `ix_completion_day` | `student_id, completed_at` | Sum completed minutes over one student's local day. |

The primary keys already start with `student_id`, so the initial design avoids separate indexes on that column. Check actual query plans with `EXPLAIN` once MySQL and representative data are available.

### Count matches without losing missing skills

The application will use the comparison service for scoring. This query provides an independent check of the counts. The placeholder is the signed-in student's ID.

```sql
SELECT COUNT(p.skill_key) AS matched_count,
       COUNT(j.skill_key) AS required_count
FROM target_jobs AS t
LEFT JOIN job_skills AS j
       ON j.student_id = t.student_id
      AND j.importance = 'REQUIRED'
LEFT JOIN profile_skills AS p
       ON p.student_id = j.student_id
      AND p.skill_key = j.skill_key
WHERE t.student_id = ?
GROUP BY t.student_id;
```

Starting with the job distinguishes an absent job (no row) from a confirmed job with only preferred skills (one row with two zero counts). The second left join keeps missing requirements in the denominator. Matching on the owner as well as the key prevents another student's Java entry from counting.

## 6. Saving changes safely

### Change a profile or job

Create the empty profile with both revisions at zero. Increment `profile_rev` once per changed save. Increment `skill_rev` only when the canonical skill set changes. Editing an education summary alone should leave the plan current. For an existing profile, job or goal, compare the submitted revision with the saved one under the account lock. If they differ, ask the student to reload. Start a new goal or job at revision 1. Increment the appropriate revision once per material change. Do not change the saved schedule when skills or job requirements change. Compare the saved source revisions and catalogue release to the live values. Offer regeneration if they differ.

### Preview and approve a plan

1. **Preview without writing.** Read one consistent snapshot. Calculate from the current skills, goal, job, plan, progress and catalogue. Send their revisions with the local date, time zone and proposed changes in the preview response. Use zero for the plan and progress revisions before the first approval. Show moved and unscheduled tasks. Cancel discards the preview.
2. **Coordinate writes.** Begin a short transaction on confirmation. The first database operation locks the signed-in student's account row with `SELECT ... FOR UPDATE`. Every profile, goal, job, plan and completion writer must take this same lock first. Never hold it while the student reviews the preview.
3. **Recheck.** Read fresh data and compare all relevant revisions, the date and zone. An intervening completion or a new local day requires a fresh preview. Return HTTP 409 on conflict. Validate the submitted changes again and recalculate from the stored data. Reject dependency cycles before replacing any rows.
4. **Apply together.** Save any changed goal, then record the resulting goal version on the plan. Advance `plan_rev` once, preserving `progress_rev`. Replace current tasks and gaps in the same transaction. Clear old slots before assigning new ones so swapping two tasks cannot collide. If a write fails, roll back the entire change.
5. **Show the result.** Read the approved state after commit. If the response is lost, reload that state before deciding whether another save is needed.

For a time-only revision, carry forward all completed members of the current plan and reschedule only unfinished tasks. When the confirmed job or profile changes, rebuild membership for the new gaps. Credit already completed exercises that still belong. If all skills match, create no new exercises. Preserve earlier completion records even when the approved list becomes empty.

### Mark one exercise complete

Lock the same account row. If the student's completion already exists, return its original result. Otherwise verify task membership under that student, take the estimate from the approved catalogue release, insert the completion, clear the task's slot or hold reason and increment `progress_rev` in one transaction. A stale preview in another tab must then fail its revision check.

### Keep history meaningful across releases

Keep every catalogue release referenced by a plan or completion available to the backend. The pinned release supplies exercise titles, associated skills, estimates, prerequisites, tie-breaking order and completion checks. Use a stable exercise key for the same learning objective. Give a materially different exercise a new key. A changed time estimate affects future work while the recorded `minutes_used` stays fixed. Before changing aliases, check for collisions in existing keys and resolve conflicting job categories explicitly. The first release keeps one current job and schedule, with one completion per exercise per student across replans. A student who needs a fresh attempt history for each job would need a separate job or attempt ID.

## 7. Walk through a missed study day

The reference job requires Java, SQL, Git, REST APIs, Spring Boot and React. The student's profile contains Java, SQL, Git and JavaScript. Docker is preferred. Exercises A through E each take 60 minutes. A and B are complete, C and D were missed on day 2, and E depends on both C and D.

| Action | What the student sees | What changes in the database |
| --- | --- | --- |
| Open day 3 with 120 minutes | C and D fit. E needs another 60 minutes. | Nothing. This is a preview. |
| Cancel | Original schedule with the missed work. | Nothing. Both completions survive. |
| Try 180 minutes | C, D and E fit in that order. | Nothing until confirmation. |
| Confirm | Three tasks on day 3. Progress remains 2 of 5. | Goal and plan revisions advance. The plan uses the new goal version. A and B retain their original completion records. |
| Add React.js to the profile | Coverage rises from 3/6 to 4/6, rounded to 67%. | The profile revisions advance. The saved plan now needs review. |

**A useful failure case.** If another tab completes C while the first tab reviews a preview, the progress revision changes. The older approval must leave C complete and ask the student to refresh.

## 8. Verification before implementation

The schema in the appendix is a design reference. A temporary SQLite adaptation passed 36 checks covering sample rows, constraints, owner-scoped calculations, a failed save and the missed-day scenario. It used SQLite types and a substitute for `CHAR_LENGTH`. These checks do not validate the MySQL engine, collation, locking, Java services or HTTP endpoints.

| SRS cases | What to verify with MySQL and the application |
| --- | --- |
| AC-01 to AC-04 | Duplicate registration, sign-out, two-account isolation, goal bounds and failed saves. |
| AC-05 to AC-08 | Manual names, aliases, classification conflicts, preferred-only jobs, empty profiles and stale plans. |
| AC-09 to AC-11 | Shared prerequisites, cycles, blocked work, oversized tasks and concurrent retries of the same completion. |
| AC-12 to AC-14 | Cancel and approve, a competing edit, a local date change, failure halfway through an update and no remaining gaps. |

During setup, apply the design to a disposable MySQL database. Inspect the foreign keys and checks. Repeat the examples with two independent connections, measure the key queries and test that only one competing approval succeeds. Record those results separately from the design checks.

<details>
<summary>Optional reference for implementation · MySQL table definitions</summary>

The order below follows dependencies. These statements are for an empty review schema. Versioned migrations and application setup come later.

```sql
CREATE TABLE accounts (
  student_id BIGINT NOT NULL AUTO_INCREMENT,
  email_key VARCHAR(254) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (student_id),
  CONSTRAINT uq_account_email UNIQUE (email_key),
  CONSTRAINT ck_accounts_email CHECK (CHAR_LENGTH(TRIM(email_key)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE profiles (
  student_id BIGINT NOT NULL,
  education TEXT NULL,
  profile_rev BIGINT NOT NULL,
  skill_rev BIGINT NOT NULL,
  PRIMARY KEY (student_id),
  CONSTRAINT fk_profiles_accounts FOREIGN KEY (student_id)
    REFERENCES accounts (student_id),
  CONSTRAINT ck_profiles_revs CHECK (profile_rev >= skill_rev AND skill_rev >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE profile_skills (
  student_id BIGINT NOT NULL,
  skill_key VARCHAR(200) NOT NULL,
  entered_name VARCHAR(160) NOT NULL,
  PRIMARY KEY (student_id, skill_key),
  CONSTRAINT fk_profile_skills_profiles FOREIGN KEY (student_id)
    REFERENCES profiles (student_id),
  CONSTRAINT ck_profile_skills_key CHECK (CHAR_LENGTH(TRIM(skill_key)) > 0),
  CONSTRAINT ck_profile_skills_name CHECK (CHAR_LENGTH(TRIM(entered_name)) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE study_goals (
  student_id BIGINT NOT NULL,
  target_role VARCHAR(160) NOT NULL,
  deadline DATE NOT NULL,
  daily_minutes SMALLINT NOT NULL,
  time_zone VARCHAR(64) NOT NULL,
  goal_rev BIGINT NOT NULL,
  PRIMARY KEY (student_id),
  CONSTRAINT fk_study_goals_accounts FOREIGN KEY (student_id)
    REFERENCES accounts (student_id),
  CONSTRAINT ck_study_goals_role CHECK (CHAR_LENGTH(TRIM(target_role)) > 0),
  CONSTRAINT ck_study_goals_minutes CHECK (daily_minutes BETWEEN 1 AND 1440),
  CONSTRAINT ck_study_goals_rev CHECK (goal_rev >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE target_jobs (
  student_id BIGINT NOT NULL,
  description MEDIUMTEXT NOT NULL,
  job_rev BIGINT NOT NULL,
  confirmed_at DATETIME(6) NOT NULL,
  PRIMARY KEY (student_id),
  CONSTRAINT fk_target_jobs_accounts FOREIGN KEY (student_id)
    REFERENCES accounts (student_id),
  CONSTRAINT ck_target_jobs_description CHECK (CHAR_LENGTH(TRIM(description)) > 0),
  CONSTRAINT ck_target_jobs_rev CHECK (job_rev >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE job_skills (
  student_id BIGINT NOT NULL,
  skill_key VARCHAR(200) NOT NULL,
  entered_name VARCHAR(160) NOT NULL,
  importance VARCHAR(9) NOT NULL,
  PRIMARY KEY (student_id, skill_key),
  CONSTRAINT fk_job_skills_target_jobs FOREIGN KEY (student_id)
    REFERENCES target_jobs (student_id),
  CONSTRAINT ck_job_skills_key CHECK (CHAR_LENGTH(TRIM(skill_key)) > 0),
  CONSTRAINT ck_job_skills_name CHECK (CHAR_LENGTH(TRIM(entered_name)) > 0),
  CONSTRAINT ck_job_skills_importance CHECK (importance IN ('REQUIRED', 'PREFERRED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE study_plans (
  student_id BIGINT NOT NULL,
  plan_rev BIGINT NOT NULL,
  progress_rev BIGINT NOT NULL,
  source_skill_rev BIGINT NOT NULL,
  source_goal_rev BIGINT NOT NULL,
  source_job_rev BIGINT NOT NULL,
  catalogue_rev VARCHAR(64) NOT NULL,
  approved_at DATETIME(6) NOT NULL,
  PRIMARY KEY (student_id),
  CONSTRAINT fk_study_plans_profiles FOREIGN KEY (student_id)
    REFERENCES profiles (student_id),
  CONSTRAINT fk_study_plans_study_goals FOREIGN KEY (student_id)
    REFERENCES study_goals (student_id),
  CONSTRAINT fk_study_plans_target_jobs FOREIGN KEY (student_id)
    REFERENCES target_jobs (student_id),
  CONSTRAINT ck_study_plans_revs CHECK (plan_rev >= 1 AND progress_rev >= 0 AND source_skill_rev >= 0 AND source_goal_rev >= 1 AND source_job_rev >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE plan_tasks (
  student_id BIGINT NOT NULL,
  exercise_key VARCHAR(96) NOT NULL,
  why_selected VARCHAR(500) NOT NULL,
  scheduled_on DATE NULL,
  day_position SMALLINT NULL,
  hold_reason VARCHAR(16) NULL,
  PRIMARY KEY (student_id, exercise_key),
  CONSTRAINT uq_plan_slot UNIQUE (student_id, scheduled_on, day_position),
  CONSTRAINT fk_plan_tasks_study_plans FOREIGN KEY (student_id)
    REFERENCES study_plans (student_id),
  CONSTRAINT ck_plan_tasks_placement CHECK ((
      scheduled_on IS NOT NULL AND day_position IS NOT NULL
      AND day_position > 0 AND hold_reason IS NULL
    ) OR (
      scheduled_on IS NULL AND day_position IS NULL
      AND (hold_reason IS NULL OR hold_reason IN
        ('DEFERRED', 'TOO_LONG', 'NO_TIME', 'BLOCKED'))
    ))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE plan_gaps (
  student_id BIGINT NOT NULL,
  skill_key VARCHAR(200) NOT NULL,
  label_at_approval VARCHAR(160) NOT NULL,
  PRIMARY KEY (student_id, skill_key),
  CONSTRAINT fk_plan_gaps_study_plans FOREIGN KEY (student_id)
    REFERENCES study_plans (student_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE exercise_completions (
  student_id BIGINT NOT NULL,
  exercise_key VARCHAR(96) NOT NULL,
  catalogue_rev VARCHAR(64) NOT NULL,
  completed_at DATETIME(6) NOT NULL,
  minutes_used INT NOT NULL,
  PRIMARY KEY (student_id, exercise_key),
  CONSTRAINT fk_exercise_completions_study_plans FOREIGN KEY (student_id)
    REFERENCES study_plans (student_id),
  CONSTRAINT ck_exercise_completions_minutes CHECK (minutes_used > 0),
  INDEX ix_completion_day (student_id, completed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;
```

</details>

### MySQL design references

- [Foreign key constraints](https://dev.mysql.com/doc/refman/8.4/en/create-table-foreign-keys.html) and [check constraints](https://dev.mysql.com/doc/refman/8.4/en/create-table-check-constraints.html)
- [Unique indexes and NULL values](https://dev.mysql.com/doc/refman/8.4/en/create-index.html) and [multiple-column indexes](https://dev.mysql.com/doc/refman/8.4/en/multiple-column-indexes.html)
- [Consistent reads](https://dev.mysql.com/doc/refman/8.4/en/innodb-consistent-read.html) and [locking reads](https://dev.mysql.com/doc/refman/8.4/en/innodb-locking-reads.html)
- [Binary collations](https://dev.mysql.com/doc/refman/8.4/en/charset-binary-collations.html)
