package com.rajat.candidates.service;

import com.rajat.candidates.dto.CandidateRequest;
import com.rajat.candidates.dto.CandidateResponse;
import com.rajat.candidates.dto.PageResponse;
import com.rajat.candidates.exception.CandidateNotFoundException;
import com.rajat.candidates.exception.DuplicateEmailException;
import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.model.CandidateStatus;
import com.rajat.candidates.repository.CandidateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

/** Business rules: unique email, "not found" handling, and cleaning up input before it is stored or searched. */
@Service
public class CandidateService {

    private static final Logger log = LoggerFactory.getLogger(CandidateService.class);
    private static final int MAX_PAGE_SIZE = 100;

    private final CandidateRepository repository;

    public CandidateService(CandidateRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public CandidateResponse create(CandidateRequest request) {
        if (repository.existsByEmail(lowercase(request.email()))) {
            throw new DuplicateEmailException();
        }
        Candidate candidate = new Candidate();
        copyFields(request, candidate);
        repository.saveAndFlush(candidate);
        log.info("Created candidate {}", candidate.getId());
        return CandidateResponse.from(candidate);
    }

    @Transactional(readOnly = true)
    public CandidateResponse get(Long id) {
        return CandidateResponse.from(findOrThrow(id));
    }

    @Transactional
    public CandidateResponse update(Long id, CandidateRequest request) {
        Candidate candidate = findOrThrow(id);
        if (repository.existsByEmailAndIdNot(lowercase(request.email()), id)) {
            throw new DuplicateEmailException();
        }
        copyFields(request, candidate);
        repository.saveAndFlush(candidate); // write now, so updatedAt is already set in the response
        log.info("Updated candidate {}", id);
        return CandidateResponse.from(candidate);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(findOrThrow(id));
        log.info("Deleted candidate {}", id);
    }

    @Transactional(readOnly = true)
    public PageResponse<CandidateResponse> search(String q, CandidateStatus status, String location, String skill,
                                                  Integer minExperience, Integer maxExperience,
                                                  int page, int size) {
        // Newest first. The page size is capped so one request can never load the whole table.
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE),
                Sort.by("id").descending());

        String text = lowercase(q);
        String pattern = (text == null) ? null : "%" + text + "%"; // % means "any characters" in SQL LIKE

        Page<Candidate> result = repository.search(pattern, status, lowercase(location), lowercase(skill),
                minExperience, maxExperience, pageable);
        return PageResponse.from(result.map(CandidateResponse::from));
    }

    private Candidate findOrThrow(Long id) {
        return repository.findById(id).orElseThrow(() -> new CandidateNotFoundException(id));
    }

    private void copyFields(CandidateRequest request, Candidate candidate) {
        candidate.setFirstName(request.firstName().trim());
        candidate.setLastName(request.lastName().trim());
        candidate.setEmail(lowercase(request.email()));
        candidate.setPhone(request.phone());
        candidate.setLocation(request.location());
        candidate.setYearsOfExperience(request.yearsOfExperience());
        candidate.setStatus(request.status());

        Set<String> skills = new HashSet<>();
        if (request.skills() != null) {
            for (String skill : request.skills()) {
                skills.add(lowercase(skill));
            }
        }
        candidate.setSkills(skills);
    }

    /** Trims and lowercases, so "Java " and "java" are treated as the same value. Blank becomes null. */
    private static String lowercase(String value) {
        return (value == null || value.isBlank()) ? null : value.trim().toLowerCase();
    }
}
