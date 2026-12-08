-- RefactorLab initial database schema (Flyway source of truth)
-- Matches JPA entities (User, Role, CodeSnippet, RefactoringRule, AnalysisResult)
-- and JdbcUserDetailsManager custom queries (users + roles) for Hibernate ddl-auto=validate.

CREATE TABLE IF NOT EXISTS users (
  id INT NOT NULL AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL,
  password VARCHAR(255) NOT NULL,
  enabled BIT NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uk_users_username UNIQUE (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS roles (
  id INT NOT NULL AUTO_INCREMENT,
  user_id INT NOT NULL,
  role VARCHAR(50) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_roles_user_id (user_id),
  CONSTRAINT fk_roles_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS code_snippet (
  id INT NOT NULL AUTO_INCREMENT,
  title VARCHAR(150) NOT NULL,
  language VARCHAR(20) NOT NULL,
  source_code TEXT NOT NULL,
  complexity_level VARCHAR(10),
  bottleneck_type VARCHAR(50),
  owner_username VARCHAR(50),
  created_at DATETIME(6),
  PRIMARY KEY (id),
  INDEX idx_code_snippet_owner_username (owner_username),
  INDEX idx_code_snippet_language (language)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS refactoring_rule (
  id INT NOT NULL AUTO_INCREMENT,
  smell_name VARCHAR(100) NOT NULL,
  category VARCHAR(50) NOT NULL,
  technique VARCHAR(100) NOT NULL,
  description VARCHAR(1000),
  modernized_example TEXT,
  PRIMARY KEY (id),
  CONSTRAINT uk_refactoring_rule_smell_name UNIQUE (smell_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS analysis_result (
  id INT NOT NULL AUTO_INCREMENT,
  snippet_id INT NOT NULL,
  engine_name VARCHAR(50),
  detected_smells VARCHAR(1000),
  suggested_techniques VARCHAR(1000),
  modernization_hint TEXT,
  modernized_example TEXT,
  source_code_snapshot TEXT,
  complexity_before VARCHAR(20),
  complexity_after VARCHAR(20),
  created_at DATETIME(6),
  review_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  reviewed_by VARCHAR(50),
  reviewed_at DATETIME(6),
  review_comment VARCHAR(500),
  PRIMARY KEY (id),
  INDEX idx_analysis_result_snippet_id (snippet_id),
  INDEX idx_analysis_result_review_status (review_status),
  CONSTRAINT fk_analysis_result_snippet FOREIGN KEY (snippet_id) REFERENCES code_snippet (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
