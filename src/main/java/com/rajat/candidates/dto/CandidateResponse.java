package com.rajat.candidates.dto;

import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.model.CandidateStatus;

import java.time.Instant;
import java.util.Set;
import java.util.TreeSet;

/** The JSON returned to the client. Kept separate from the entity so the API does not expose the database model. */
public record CandidateResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String location,
        Integer yearsOfExperience,
        Set<String> skills,
        CandidateStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public static CandidateResponse from(Candidate candidate) {
        return new CandidateResponse(
                candidate.getId(),
                candidate.getFirstName(),
                candidate.getLastName(),
                candidate.getEmail(),
                candidate.getPhone(),
                candidate.getLocation(),
                candidate.getYearsOfExperience(),
                new TreeSet<>(candidate.getSkills()), // sorted, so the output order is always the same
                candidate.getStatus(),
                candidate.getCreatedAt(),
                candidate.getUpdatedAt());
    }
}
