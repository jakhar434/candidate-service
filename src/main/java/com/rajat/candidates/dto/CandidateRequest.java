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

/** The JSON body for creating or updating a candidate. The annotations are the validation rules. */
public record CandidateRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Email @Size(max = 255) String email,
        @Pattern(regexp = "[0-9+() -]{7,20}", message = "must be 7 to 20 characters: digits, spaces, + ( ) -") String phone,
        @Size(max = 100) String location,
        @Min(0) @Max(50) Integer yearsOfExperience,
        Set<@NotBlank @Size(max = 50) String> skills,
        @NotNull CandidateStatus status) {
}
