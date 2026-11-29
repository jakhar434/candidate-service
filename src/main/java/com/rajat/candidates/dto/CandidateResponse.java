package com.rajat.candidates.dto;

import com.rajat.candidates.model.CandidateStatus;

import java.time.Instant;
import java.util.List;

/**
 * What the API returns. Kept separate from the entity so the database schema
 * can change without breaking API clients (and vice versa).
 */
public record CandidateResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String location,
        String currentTitle,
        Integer yearsOfExperience,
        List<String> skills,
        CandidateStatus status,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
