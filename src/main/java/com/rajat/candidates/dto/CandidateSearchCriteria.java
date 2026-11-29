package com.rajat.candidates.dto;

import com.rajat.candidates.model.CandidateStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Optional query parameters for GET /api/v1/candidates.
 * Every parameter is optional; the ones that are given are combined with AND.
 */
public record CandidateSearchCriteria(
        @Schema(description = "Free text, case-insensitive, matched against first name, last name, email and current title")
        @Size(max = 100) String q,

        @Schema(description = "Exact pipeline status")
        CandidateStatus status,

        @Schema(description = "Exact location, case-insensitive")
        @Size(max = 100) String location,

        @Schema(description = "Candidate must have ALL of these skills, e.g. skills=java,spring")
        @Size(max = 10) List<@NotBlank @Size(max = 50) String> skills,

        @Schema(description = "Minimum years of experience (inclusive)")
        @Min(0) @Max(50) Integer minExperience,

        @Schema(description = "Maximum years of experience (inclusive)")
        @Min(0) @Max(50) Integer maxExperience) {
}
