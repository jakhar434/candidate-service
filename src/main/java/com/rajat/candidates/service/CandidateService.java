package com.rajat.candidates.service;

import com.rajat.candidates.dto.CandidateRequest;
import com.rajat.candidates.dto.CandidateResponse;
import com.rajat.candidates.dto.CandidateSearchCriteria;
import com.rajat.candidates.dto.PageResponse;
import com.rajat.candidates.exception.CandidateNotFoundException;
import com.rajat.candidates.exception.DuplicateEmailException;
import com.rajat.candidates.exception.InvalidRequestException;
import com.rajat.candidates.mapper.CandidateMapper;
import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.repository.CandidateRepository;
import com.rajat.candidates.repository.CandidateSpecifications;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Business rules for candidates. Every public method runs in a transaction and returns DTOs,
 * so entities never leave this layer.
 * Logs contain ids only, never names, emails or phone numbers.
 */
@Service
public class CandidateService {

    private static final Logger log = LoggerFactory.getLogger(CandidateService.class);

    /** Fields clients may sort by. Kept in the order shown in error messages. */
    private static final List<String> SORTABLE_FIELDS =
            List.of("createdAt", "updatedAt", "firstName", "lastName", "yearsOfExperience");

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

    /** Search and filter with paging. Only known fields can be used for sorting. */
    @Transactional(readOnly = true)
    public PageResponse<CandidateResponse> search(CandidateSearchCriteria criteria, Pageable pageable) {
        if (criteria.minExperience() != null && criteria.maxExperience() != null
                && criteria.minExperience() > criteria.maxExperience()) {
            throw new InvalidRequestException("minExperience must not be greater than maxExperience");
        }

        Page<CandidateResponse> page = repository
                .findAll(CandidateSpecifications.matching(criteria), withSafeSort(pageable))
                .map(CandidateMapper::toResponse);
        return PageResponse.from(page);
    }

    private Candidate findOrThrow(Long id) {
        return repository.findById(id).orElseThrow(() -> new CandidateNotFoundException(id));
    }

    /**
     * Rejects sorting on fields that are not on the allowed list (unknown or unindexed columns),
     * and adds the id as a tie-breaker so rows with the same sort value never swap between pages.
     */
    private static Pageable withSafeSort(Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new InvalidRequestException("Cannot sort by '" + order.getProperty()
                        + "'. Allowed fields: " + String.join(", ", SORTABLE_FIELDS));
            }
        }
        Sort.Direction tieBreakerDirection = pageable.getSort().stream()
                .findFirst()
                .map(Sort.Order::getDirection)
                .orElse(Sort.Direction.ASC);
        Sort sort = pageable.getSort().and(Sort.by(tieBreakerDirection, "id"));
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
    }
}
