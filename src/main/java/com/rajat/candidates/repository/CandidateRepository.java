package com.rajat.candidates.repository;

import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.model.CandidateStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Spring Data generates the implementation. save, findById, delete and so on come from JpaRepository. */
public interface CandidateRepository extends JpaRepository<Candidate, Long> {

    boolean existsByEmail(String email);

    /** Is this email used by a candidate other than the one with this id? */
    boolean existsByEmailAndIdNot(String email, Long id);

    /**
     * Search with optional filters. A filter that is null is skipped, because
     * "(:x IS NULL OR ...)" is then true for every row. The filters that are given are combined with AND.
     * The caller passes q, location and skill in lowercase; q already has the % wildcards around it.
     */
    @Query("""
            SELECT c FROM Candidate c
            WHERE (:q IS NULL OR lower(concat(c.firstName, ' ', c.lastName)) LIKE :q OR c.email LIKE :q)
              AND (:status IS NULL OR c.status = :status)
              AND (:location IS NULL OR lower(c.location) = :location)
              AND (:skill IS NULL OR :skill MEMBER OF c.skills)
              AND (:minExperience IS NULL OR c.yearsOfExperience >= :minExperience)
              AND (:maxExperience IS NULL OR c.yearsOfExperience <= :maxExperience)
            """)
    Page<Candidate> search(String q, CandidateStatus status, String location, String skill,
                           Integer minExperience, Integer maxExperience, Pageable pageable);
}
