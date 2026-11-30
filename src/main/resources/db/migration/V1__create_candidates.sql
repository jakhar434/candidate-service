-- Flyway runs this file once, the first time the application starts against an empty database.

CREATE TABLE candidates (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    first_name          VARCHAR(100) NOT NULL,
    last_name           VARCHAR(100) NOT NULL,
    email               VARCHAR(255) NOT NULL UNIQUE,   -- stored in lowercase, so "A@x.com" and "a@x.com" are the same
    phone               VARCHAR(20),
    location            VARCHAR(100),
    years_of_experience INT,
    status              VARCHAR(20)  NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL
);

-- One row per skill. Deleting a candidate deletes their skills too.
CREATE TABLE candidate_skills (
    candidate_id BIGINT      NOT NULL REFERENCES candidates (id) ON DELETE CASCADE,
    skill        VARCHAR(50) NOT NULL,   -- stored in lowercase
    PRIMARY KEY (candidate_id, skill)
);

-- One index per filter, so a search does not have to read the whole table.
CREATE INDEX idx_candidates_status     ON candidates (status);
CREATE INDEX idx_candidates_location   ON candidates (lower(location));
CREATE INDEX idx_candidates_experience ON candidates (years_of_experience);
CREATE INDEX idx_candidate_skills_skill ON candidate_skills (skill);
