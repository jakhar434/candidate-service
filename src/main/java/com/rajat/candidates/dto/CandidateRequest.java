package com.rajat.candidates.dto;

import com.rajat.candidates.model.CandidateStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

/**
 * Request body for POST (create) and PUT (full update).
 * PUT replaces the whole candidate, so both operations share the same shape and rules.
 */
public record CandidateRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Email @Size(max = 255) String email,
        @Pattern(regexp = "^\\+?[0-9 ()-]{7,19}$",
                message = "must be 7-20 characters: digits, spaces, '-', '(' or ')', with an optional leading '+'")
        String phone,
        @Size(max = 100) String location,
        @Size(max = 100) String currentTitle,
        @Min(0) @Max(50) Integer yearsOfExperience,
        @Size(max = 30) Set<@NotBlank @Size(max = 50) String> skills,
        @NotNull CandidateStatus status) {
}
