package com.rajat.candidates.repository;

import com.rajat.candidates.dto.CandidateSearchCriteria;
import com.rajat.candidates.model.Candidate;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Builds the WHERE clause for candidate search. Each criterion that is present adds one condition,
 * and all conditions are combined with AND. Values are always sent to the database as bind
 * parameters, never concatenated into SQL, so user input cannot inject SQL.
 */
public final class CandidateSpecifications {

    private static final char LIKE_ESCAPE = '\\';

    private CandidateSpecifications() {
    }

    public static Specification<Candidate> matching(CandidateSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (hasText(criteria.q())) {
                String pattern = "%" + escapeLikeWildcards(normalize(criteria.q())) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("firstName")), pattern, LIKE_ESCAPE),
                        cb.like(cb.lower(root.get("lastName")), pattern, LIKE_ESCAPE),
                        cb.like(root.get("email"), pattern, LIKE_ESCAPE), // emails are stored lowercase
                        cb.like(cb.lower(root.get("currentTitle")), pattern, LIKE_ESCAPE)));
            }

            if (criteria.status() != null) {
                predicates.add(cb.equal(root.get("status"), criteria.status()));
            }

            if (hasText(criteria.location())) {
                // lower(location) matches the idx_candidates_location index
                predicates.add(cb.equal(cb.lower(root.get("location")), normalize(criteria.location())));
            }

            // One condition per skill, so the candidate must have all of them. MEMBER OF becomes a
            // sub-query, so a candidate appears once in the results even when several skills match.
            for (String skill : normalizeAll(criteria.skills())) {
                predicates.add(cb.isMember(skill, root.<Set<String>>get("skills")));
            }

            if (criteria.minExperience() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("yearsOfExperience"), criteria.minExperience()));
            }
            if (criteria.maxExperience() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("yearsOfExperience"), criteria.maxExperience()));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** Makes % and _ typed by a user match literally instead of acting as LIKE wildcards. */
    static String escapeLikeWildcards(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static Set<String> normalizeAll(List<String> values) {
        if (values == null) {
            return Set.of();
        }
        return values.stream().filter(CandidateSpecifications::hasText)
                .map(CandidateSpecifications::normalize)
                .collect(Collectors.toSet());
    }
}
