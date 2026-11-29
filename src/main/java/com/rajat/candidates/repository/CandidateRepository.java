package com.rajat.candidates.repository;

import com.rajat.candidates.model.Candidate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Spring Data generates the implementation. JpaSpecificationExecutor adds
 * findAll(Specification, Pageable), which the search endpoint uses for dynamic filters.
 */
public interface CandidateRepository extends JpaRepository<Candidate, Long>, JpaSpecificationExecutor<Candidate> {

    boolean existsByEmail(String email);

    /** Used on update: is this email taken by a different candidate? */
    boolean existsByEmailAndIdNot(String email, Long id);
}
