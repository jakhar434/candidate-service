package com.rajat.candidates.mapper;

import com.rajat.candidates.dto.CandidateRequest;
import com.rajat.candidates.dto.CandidateResponse;
import com.rajat.candidates.model.Candidate;

import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Converts between API records and the entity, and normalizes input so data is stored consistently:
 * text is trimmed, empty optional text becomes null, and email and skills are lowercased.
 * Written by hand (no mapping library) so every conversion is visible and easy to debug.
 */
public final class CandidateMapper {

    private CandidateMapper() {
    }

    /** Copies every field from the request onto the entity. Used for create and for full update (PUT). */
    public static void copyToEntity(CandidateRequest request, Candidate candidate) {
        candidate.setFirstName(request.firstName().trim());
        candidate.setLastName(request.lastName().trim());
        candidate.setEmail(normalizeEmail(request.email()));
        candidate.setPhone(trimToNull(request.phone()));
        candidate.setLocation(trimToNull(request.location()));
        candidate.setCurrentTitle(trimToNull(request.currentTitle()));
        candidate.setYearsOfExperience(request.yearsOfExperience());
        candidate.setStatus(request.status());
        candidate.setSkills(normalizeSkills(request.skills()));
    }

    public static CandidateResponse toResponse(Candidate candidate) {
        return new CandidateResponse(
                candidate.getId(),
                candidate.getFirstName(),
                candidate.getLastName(),
                candidate.getEmail(),
                candidate.getPhone(),
                candidate.getLocation(),
                candidate.getCurrentTitle(),
                candidate.getYearsOfExperience(),
                candidate.getSkills().stream().sorted().toList(),
                candidate.getStatus(),
                candidate.getCreatedAt(),
                candidate.getUpdatedAt(),
                candidate.getVersion());
    }

    /** Locale.ROOT avoids locale-specific surprises (for example the Turkish dotless 'i'). */
    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public static Set<String> normalizeSkills(Collection<String> skills) {
        if (skills == null) {
            return Set.of();
        }
        return skills.stream()
                .map(skill -> skill.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
