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
  CONSTRAINT ck_study_plans_catalogue CHECK (CHAR_LENGTH(TRIM(catalogue_rev)) > 0),
  CONSTRAINT ck_study_plans_revs CHECK (
    plan_rev >= 1 AND progress_rev >= 0 AND source_skill_rev >= 0
    AND source_goal_rev >= 1 AND source_job_rev >= 1
  )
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
  CONSTRAINT ck_plan_tasks_key CHECK (CHAR_LENGTH(TRIM(exercise_key)) > 0),
  CONSTRAINT ck_plan_tasks_reason CHECK (CHAR_LENGTH(TRIM(why_selected)) > 0),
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
    REFERENCES study_plans (student_id),
  CONSTRAINT ck_plan_gaps_key CHECK (CHAR_LENGTH(TRIM(skill_key)) > 0),
  CONSTRAINT ck_plan_gaps_label CHECK (CHAR_LENGTH(TRIM(label_at_approval)) > 0)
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
  CONSTRAINT ck_exercise_completions_key CHECK (CHAR_LENGTH(TRIM(exercise_key)) > 0),
  CONSTRAINT ck_exercise_completions_catalogue CHECK (CHAR_LENGTH(TRIM(catalogue_rev)) > 0),
  CONSTRAINT ck_exercise_completions_minutes CHECK (minutes_used > 0),
  INDEX ix_completion_day (student_id, completed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;
