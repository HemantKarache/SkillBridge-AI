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
