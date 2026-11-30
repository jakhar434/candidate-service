package com.rajat.candidates.service;

import com.rajat.candidates.dto.CandidateRequest;
import com.rajat.candidates.dto.CandidateResponse;
import com.rajat.candidates.exception.CandidateNotFoundException;
import com.rajat.candidates.exception.DuplicateEmailException;
import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.repository.CandidateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.Optional;
import java.util.Set;

import static com.rajat.candidates.model.CandidateStatus.INTERVIEWING;
import static com.rajat.candidates.model.CandidateStatus.NEW;
import static com.rajat.candidates.support.TestCandidates.candidate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests for the business rules. The repository is a mock, so no database or Spring is needed. */
@ExtendWith(MockitoExtension.class)
class CandidateServiceTest {

    @Mock
    private CandidateRepository repository;

    @InjectMocks
    private CandidateService service;

    @Test
    void createStoresEmailAndSkillsInLowercase() {
        CandidateRequest request = new CandidateRequest("Asha", "Rao", "Asha@Example.COM", null,
                "Bengaluru", 5, Set.of("Java", "SPRING"), NEW);

        CandidateResponse response = service.create(request);

        assertThat(response.email()).isEqualTo("asha@example.com");
        assertThat(response.skills()).containsExactly("java", "spring");
        verify(repository).saveAndFlush(any(Candidate.class));
    }

    @Test
    void createRejectsEmailThatIsAlreadyUsed() {
        when(repository.existsByEmail("asha@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request("ASHA@example.com")))
                .isInstanceOf(DuplicateEmailException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void getThrowsWhenCandidateDoesNotExist() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L))
                .isInstanceOf(CandidateNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void updateReplacesTheStoredFields() {
        when(repository.findById(1L)).thenReturn(Optional.of(candidate("Asha", "Rao", "asha@example.com")));
        CandidateRequest request = new CandidateRequest("Asha", "Rao", "asha@example.com", null,
                "Pune", 6, Set.of("kafka"), INTERVIEWING);

        CandidateResponse response = service.update(1L, request);

        assertThat(response.location()).isEqualTo("Pune");
        assertThat(response.yearsOfExperience()).isEqualTo(6);
        assertThat(response.status()).isEqualTo(INTERVIEWING);
        assertThat(response.skills()).containsExactly("kafka");
    }

    @Test
    void updateRejectsEmailUsedByAnotherCandidate() {
        when(repository.findById(1L)).thenReturn(Optional.of(candidate("Asha", "Rao", "asha@example.com")));
        when(repository.existsByEmailAndIdNot("ravi@example.com", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, request("ravi@example.com")))
                .isInstanceOf(DuplicateEmailException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void deleteThrowsWhenCandidateDoesNotExist() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(CandidateNotFoundException.class);
        verify(repository, never()).delete(any(Candidate.class));
    }

    @Test
    void searchLowercasesFiltersAndCapsThePageSize() {
        when(repository.search(any(), any(), any(), any(), any(), any(), any())).thenReturn(Page.empty());

        service.search(" Asha ", NEW, "BENGALURU", "Java", 2, 8, 0, 500);

        verify(repository).search("%asha%", NEW, "bengaluru", "java", 2, 8,
                PageRequest.of(0, 100, Sort.by("id").descending()));
    }

    @Test
    void searchWithoutFiltersPassesNulls() {
        when(repository.search(any(), any(), any(), any(), any(), any(), any())).thenReturn(Page.empty());

        service.search(null, null, " ", null, null, null, 0, 20);

        verify(repository).search(null, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by("id").descending()));
    }

    private static CandidateRequest request(String email) {
        return new CandidateRequest("Asha", "Rao", email, null, "Bengaluru", 5, Set.of("java"), NEW);
    }
}
