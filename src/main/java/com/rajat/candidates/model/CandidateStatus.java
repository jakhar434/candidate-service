package com.rajat.candidates.model;

/**
 * Where a candidate is in the hiring pipeline.
 * Stored as text; the database CHECK constraint in V1__create_candidates.sql lists the same values.
 */
public enum CandidateStatus {
    NEW,
    SCREENING,
    INTERVIEWING,
    OFFERED,
    HIRED,
    REJECTED
}
