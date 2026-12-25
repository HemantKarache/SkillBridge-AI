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
