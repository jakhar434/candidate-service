-- Candidates and their skills.
-- The database enforces the core rules too (NOT NULL, UNIQUE, CHECK), so bad data is rejected
-- even if it bypasses the API (for example a manual SQL fix or a bug in a future code path).

CREATE TABLE candidates (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    first_name          VARCHAR(100) NOT NULL,
    last_name           VARCHAR(100) NOT NULL,
    email               VARCHAR(255) NOT NULL,   -- stored lowercase by the application
    phone               VARCHAR(20),
    location            VARCHAR(100),
    current_title       VARCHAR(100),
    years_of_experience INT,
    status              VARCHAR(20)  NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL,
    version             BIGINT       NOT NULL DEFAULT 0,   -- optimistic locking

    CONSTRAINT uk_candidates_email UNIQUE (email),
    CONSTRAINT ck_candidates_experience CHECK (years_of_experience BETWEEN 0 AND 50),
    CONSTRAINT ck_candidates_status CHECK (status IN ('NEW', 'SCREENING', 'INTERVIEWING', 'OFFERED', 'HIRED', 'REJECTED'))
);

-- One index per filter, plus one matching the default sort order (newest first, id as tie-breaker).
CREATE INDEX idx_candidates_status     ON candidates (status);
CREATE INDEX idx_candidates_location   ON candidates (lower(location));
CREATE INDEX idx_candidates_experience ON candidates (years_of_experience);
CREATE INDEX idx_candidates_created_at ON candidates (created_at, id);

-- Skills get their own table so "java" never matches "javascript" and the filter can use an index.
CREATE TABLE candidate_skills (
    candidate_id BIGINT      NOT NULL REFERENCES candidates (id) ON DELETE CASCADE,
    skill        VARCHAR(50) NOT NULL,   -- stored lowercase by the application
    PRIMARY KEY (candidate_id, skill)
);

CREATE INDEX idx_candidate_skills_skill ON candidate_skills (skill);
