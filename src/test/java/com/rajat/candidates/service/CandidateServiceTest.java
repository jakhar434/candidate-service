package com.rajat.candidates.service;

import com.rajat.candidates.dto.CandidateRequest;
import com.rajat.candidates.dto.CandidateResponse;
import com.rajat.candidates.dto.CandidateSearchCriteria;
import com.rajat.candidates.exception.CandidateNotFoundException;
import com.rajat.candidates.exception.DuplicateEmailException;
import com.rajat.candidates.exception.InvalidRequestException;
import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.model.CandidateStatus;
import com.rajat.candidates.repository.CandidateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.Optional;
import java.util.Set;

import static com.rajat.candidates.support.TestCandidates.candidate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit tests for business rules. The repository is mocked, so no database or Spring context is needed. */
@ExtendWith(MockitoExtension.class)
class CandidateServiceTest {

    @Mock
    private CandidateRepository repository;

    @InjectMocks
    private CandidateService service;

    @Test
    void createNormalizesInputBeforeSaving() {
        when(repository.existsByEmail("asha@example.com")).thenReturn(false);
        when(repository.saveAndFlush(any(Candidate.class))).thenAnswer(call -> call.getArgument(0));

        CandidateRequest request = new CandidateRequest(" Asha ", " Rao ", "Asha@Example.COM", null,
                "  ", "Engineer", 4, Set.of(" Java ", "SPRING"), CandidateStatus.NEW);

        CandidateResponse response = service.create(request);

        assertThat(response.firstName()).isEqualTo("Asha");
        assertThat(response.lastName()).isEqualTo("Rao");
        assertThat(response.email()).isEqualTo("asha@example.com");
        assertThat(response.location()).as("blank optional text is stored as null").isNull();
        assertThat(response.skills()).containsExactly("java", "spring");
    }

    @Test
    void createRejectsEmailThatIsAlreadyUsed() {
        when(repository.existsByEmail("asha@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request("ASHA@example.com", CandidateStatus.NEW)))
                .isInstanceOf(DuplicateEmailException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void getThrowsNotFoundForUnknownId() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L))
                .isInstanceOf(CandidateNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void updateReplacesAllFields() {
        Candidate existing = candidate("Asha", "Rao", "asha@example.com");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.existsByEmailAndIdNot("asha.rao@example.com", 1L)).thenReturn(false);
        when(repository.saveAndFlush(existing)).thenReturn(existing);

        CandidateRequest request = new CandidateRequest("Asha", "Rao", "asha.rao@example.com", null,
                null, "Tech Lead", 8, Set.of("Kotlin"), CandidateStatus.INTERVIEWING);

        CandidateResponse response = service.update(1L, request);

        assertThat(response.email()).isEqualTo("asha.rao@example.com");
        assertThat(response.status()).isEqualTo(CandidateStatus.INTERVIEWING);
        assertThat(response.skills()).containsExactly("kotlin");
        assertThat(response.location()).as("PUT replaces every field, so omitted fields are cleared").isNull();
    }

    @Test
    void updateRejectsEmailUsedByAnotherCandidate() {
        when(repository.findById(1L)).thenReturn(Optional.of(candidate("Asha", "Rao", "asha@example.com")));
        when(repository.existsByEmailAndIdNot("ravi@example.com", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, request("ravi@example.com", CandidateStatus.NEW)))
                .isInstanceOf(DuplicateEmailException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void updateThrowsNotFoundForUnknownId() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, request("asha@example.com", CandidateStatus.NEW)))
                .isInstanceOf(CandidateNotFoundException.class);
    }

    @Test
    void deleteRemovesExistingCandidate() {
        Candidate existing = candidate("Asha", "Rao", "asha@example.com");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        service.delete(1L);

        verify(repository).delete(existing);
    }

    @Test
    void deleteThrowsNotFoundForUnknownId() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(CandidateNotFoundException.class);
        verify(repository, never()).delete(any(Candidate.class));
    }

    @Test
    void searchRejectsSortFieldThatIsNotAllowed() {
        Pageable sortByEmail = PageRequest.of(0, 20, Sort.by("email"));

        assertThatThrownBy(() -> service.search(noFilters(), sortByEmail))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Cannot sort by 'email'");
        verifyNoInteractions(repository);
    }

    @Test
    void searchRejectsMinExperienceGreaterThanMax() {
        CandidateSearchCriteria criteria = new CandidateSearchCriteria(null, null, null, null, 8, 3);

        assertThatThrownBy(() -> service.search(criteria, PageRequest.of(0, 20)))
                .isInstanceOf(InvalidRequestException.class);
        verifyNoInteractions(repository);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchAddsIdAsTieBreakerInTheSameDirection() {
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        service.search(noFilters(), PageRequest.of(1, 10, Sort.by(Sort.Direction.DESC, "createdAt")));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getSort()).containsExactly(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    }

    private static CandidateSearchCriteria noFilters() {
        return new CandidateSearchCriteria(null, null, null, null, null, null);
    }

    private static CandidateRequest request(String email, CandidateStatus status) {
        return new CandidateRequest("Asha", "Rao", email, "+91 98765 43210", "Bengaluru",
                "Software Engineer", 5, Set.of("java"), status);
    }
}
