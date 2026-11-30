package com.rajat.candidates.repository;

import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.model.CandidateStatus;
import com.rajat.candidates.support.EmbeddedPostgresSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.rajat.candidates.model.CandidateStatus.INTERVIEWING;
import static com.rajat.candidates.model.CandidateStatus.NEW;
import static com.rajat.candidates.model.CandidateStatus.SCREENING;
import static com.rajat.candidates.support.TestCandidates.candidate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests the search query and the schema against a real PostgreSQL (started by EmbeddedPostgresSupport).
 * Each test runs in a transaction that is rolled back afterwards.
 */
@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use our PostgreSQL, not an in-memory database
class CandidateRepositoryTest extends EmbeddedPostgresSupport {

    private static final Pageable FIRST_PAGE = PageRequest.of(0, 20, Sort.by("id").descending());

    @Autowired
    private CandidateRepository repository;

    @BeforeEach
    void insertThreeCandidates() {
        repository.deleteAll();
        save("Asha", "Rao", "asha@example.com", "Bengaluru", 5, INTERVIEWING, "java", "spring");
        save("Ravi", "Kumar", "ravi@example.com", "Pune", 2, NEW, "javascript", "react");
        save("Meera", "Iyer", "meera@example.com", "bengaluru", 8, SCREENING, "python", "java");
    }

    @Test
    void noFiltersReturnsEveryone() {
        assertThat(search(null, null, null, null, null, null)).containsExactlyInAnyOrder("Asha", "Ravi", "Meera");
    }

    @Test
    void textSearchMatchesNameOrEmail() {
        assertThat(search("%asha%", null, null, null, null, null)).containsExactly("Asha");
        assertThat(search("%asha rao%", null, null, null, null, null)).containsExactly("Asha");
        assertThat(search("%ravi@example%", null, null, null, null, null)).containsExactly("Ravi");
    }

    @Test
    void filtersByStatus() {
        assertThat(search(null, NEW, null, null, null, null)).containsExactly("Ravi");
    }

    @Test
    void filtersByLocationIgnoringCase() {
        assertThat(search(null, null, "bengaluru", null, null, null)).containsExactlyInAnyOrder("Asha", "Meera");
    }

    @Test
    void skillFilterMatchesTheWholeSkillName() {
        // "java" must not match Ravi's "javascript"
        assertThat(search(null, null, null, "java", null, null)).containsExactlyInAnyOrder("Asha", "Meera");
    }

    @Test
    void filtersByExperienceRange() {
        assertThat(search(null, null, null, null, 5, 8)).containsExactlyInAnyOrder("Asha", "Meera");
        assertThat(search(null, null, null, null, 6, null)).containsExactly("Meera");
        assertThat(search(null, null, null, null, null, 2)).containsExactly("Ravi");
    }

    @Test
    void severalFiltersAreCombinedWithAnd() {
        assertThat(search(null, null, "bengaluru", "java", 6, null)).containsExactly("Meera");
        assertThat(search("%asha%", NEW, null, null, null, null)).isEmpty();
    }

    @Test
    void returnsOnePageAtATimeNewestFirst() {
        Pageable twoPerPage = PageRequest.of(0, 2, Sort.by("id").descending());

        Page<Candidate> page = repository.search(null, null, null, null, null, null, twoPerPage);

        assertThat(page.getContent()).extracting(Candidate::getFirstName).containsExactly("Meera", "Ravi");
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    @Test
    void savedCandidateGetsIdTimestampsAndSkills() {
        Candidate saved = repository.saveAndFlush(candidate("John", "Mathew", "john@example.com"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getSkills()).containsExactlyInAnyOrder("java", "spring");
    }

    @Test
    void databaseRejectsDuplicateEmail() {
        assertThatThrownBy(() -> repository.saveAndFlush(candidate("Other", "Person", "asha@example.com")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void save(String firstName, String lastName, String email, String location, int experience,
                      CandidateStatus status, String... skills) {
        Candidate candidate = candidate(firstName, lastName, email);
        candidate.setLocation(location);
        candidate.setYearsOfExperience(experience);
        candidate.setStatus(status);
        candidate.setSkills(new HashSet<>(Set.of(skills)));
        repository.saveAndFlush(candidate);
    }

    /** Runs the search and returns the first names of the matches. */
    private List<String> search(String q, CandidateStatus status, String location, String skill,
                                Integer minExperience, Integer maxExperience) {
        return repository.search(q, status, location, skill, minExperience, maxExperience, FIRST_PAGE)
                .map(Candidate::getFirstName)
                .getContent();
    }
}
