package com.rajat.candidates.service;

import com.rajat.candidates.dto.CandidateRequest;
import com.rajat.candidates.dto.CandidateResponse;
import com.rajat.candidates.exception.CandidateNotFoundException;
import com.rajat.candidates.exception.DuplicateEmailException;
import com.rajat.candidates.mapper.CandidateMapper;
import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.repository.CandidateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business rules for candidates. Every public method runs in a transaction and returns DTOs,
 * so entities never leave this layer.
 * Logs contain ids only, never names, emails or phone numbers.
 */
@Service
public class CandidateService {

    private static final Logger log = LoggerFactory.getLogger(CandidateService.class);

    private final CandidateRepository repository;

    public CandidateService(CandidateRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public CandidateResponse create(CandidateRequest request) {
        String email = CandidateMapper.normalizeEmail(request.email());
        // Friendly early check. Two simultaneous requests can both pass it; the database
        // UNIQUE constraint then rejects the second one and the error handler returns 409.
        if (repository.existsByEmail(email)) {
            throw new DuplicateEmailException();
        }

        Candidate candidate = new Candidate();
        CandidateMapper.copyToEntity(request, candidate);
        Candidate saved = repository.saveAndFlush(candidate);

        log.info("Created candidate id={}", saved.getId());
        return CandidateMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public CandidateResponse get(Long id) {
        return CandidateMapper.toResponse(findOrThrow(id));
    }

    @Transactional
    public CandidateResponse update(Long id, CandidateRequest request) {
        Candidate candidate = findOrThrow(id);
        String email = CandidateMapper.normalizeEmail(request.email());
        if (repository.existsByEmailAndIdNot(email, id)) {
            throw new DuplicateEmailException();
        }

        CandidateMapper.copyToEntity(request, candidate);
        // Flush now (not at commit) so the response shows the new version and updatedAt.
        Candidate saved = repository.saveAndFlush(candidate);

        log.info("Updated candidate id={} version={}", id, saved.getVersion());
        return CandidateMapper.toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        Candidate candidate = findOrThrow(id);
        repository.delete(candidate);
        log.info("Deleted candidate id={}", id);
    }

    private Candidate findOrThrow(Long id) {
        return repository.findById(id).orElseThrow(() -> new CandidateNotFoundException(id));
    }
}
