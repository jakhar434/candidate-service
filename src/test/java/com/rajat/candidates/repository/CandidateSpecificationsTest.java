package com.rajat.candidates.repository;

import com.rajat.candidates.dto.CandidateSearchCriteria;
import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.model.CandidateStatus;
import com.rajat.candidates.support.EmbeddedPostgresSupport;
import com.rajat.candidates.support.TestCandidates;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Search and filter queries, executed against real PostgreSQL with a small fixed data set. */
@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CandidateSpecificationsTest extends EmbeddedPostgresSupport {

    @Autowired
    private CandidateRepository repository;

    @BeforeEach
    void createCandidates() {
        repository.deleteAll();
        repository.saveAll(List.of(
                candidate("Asha", "Rao", "asha@example.com", "Bengaluru", "Backend Engineer", 5,
                        CandidateStatus.INTERVIEWING, "java", "spring"),
                candidate("Ravi", "Kumar", "ravi@example.com", "Pune", "Frontend Engineer", 2,
                        CandidateStatus.NEW, "javascript", "react"),
                candidate("Meera", "Iyer", "meera@example.com", "bengaluru", "Data Scientist", 8,
                        CandidateStatus.SCREENING, "python", "java"),
                candidate("John", "Mathew", "john_m@example.com", "Hyderabad", "QA Engineer", 1,
                        CandidateStatus.REJECTED, "selenium")));
        repository.flush();
    }

    @Test
    void noCriteriaReturnsEveryone() {
        assertThat(search(new CandidateSearchCriteria(null, null, null, null, null, null)))
                .containsExactly("Asha", "John", "Meera", "Ravi");
    }

    @Test
    void textSearchIsCaseInsensitiveAcrossNameEmailAndTitle() {
        assertThat(search(text("ENGINEER"))).containsExactly("Asha", "John", "Ravi");
        assertThat(search(text("iyer"))).containsExactly("Meera");
        assertThat(search(text("ravi@"))).containsExactly("Ravi");
    }

    @Test
    void textSearchTreatsLikeWildcardsAsPlainCharacters() {
        assertThat(search(text("_"))).as("'_' is literal, not 'any character'").containsExactly("John");
        assertThat(search(text("%"))).as("'%' is literal, not 'anything'").isEmpty();
    }

    @Test
    void filtersByStatus() {
        assertThat(search(new CandidateSearchCriteria(null, CandidateStatus.SCREENING, null, null, null, null)))
                .containsExactly("Meera");
    }

    @Test
    void locationFilterIsExactButCaseInsensitive() {
        assertThat(search(location("BENGALURU"))).containsExactly("Asha", "Meera");
        assertThat(search(location("Bengal"))).isEmpty();
    }

    @Test
    void skillsFilterMatchesWholeSkillsAndRequiresAllOfThem() {
        assertThat(search(skills("java"))).as("'java' must not match 'javascript'").containsExactly("Asha", "Meera");
        assertThat(search(skills("Java ", "SPRING"))).containsExactly("Asha");
        assertThat(search(skills("java", "react"))).isEmpty();
    }

    @Test
    void experienceRangeIsInclusive() {
        assertThat(search(new CandidateSearchCriteria(null, null, null, null, 2, 5))).containsExactly("Asha", "Ravi");
    }

    @Test
    void combinesFiltersWithAnd() {
        CandidateSearchCriteria criteria =
                new CandidateSearchCriteria("engineer", null, "bengaluru", List.of("java"), 3, null);

        assertThat(search(criteria)).containsExactly("Asha");
    }

    @Test
    void returnsRequestedPageWithTotals() {
        CandidateSearchCriteria everyone = new CandidateSearchCriteria(null, null, null, null, null, null);

        Page<Candidate> firstPage = repository.findAll(CandidateSpecifications.matching(everyone),
                PageRequest.of(0, 2, Sort.by("firstName")));
        Page<Candidate> secondPage = repository.findAll(CandidateSpecifications.matching(everyone),
                PageRequest.of(1, 2, Sort.by("firstName")));

        assertThat(firstPage.getContent()).extracting(Candidate::getFirstName).containsExactly("Asha", "John");
        assertThat(secondPage.getContent()).extracting(Candidate::getFirstName).containsExactly("Meera", "Ravi");
        assertThat(firstPage.getTotalElements()).isEqualTo(4);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
    }

    private List<String> search(CandidateSearchCriteria criteria) {
        return repository.findAll(CandidateSpecifications.matching(criteria), Sort.by("firstName")).stream()
                .map(Candidate::getFirstName)
                .toList();
    }

    private static CandidateSearchCriteria text(String q) {
        return new CandidateSearchCriteria(q, null, null, null, null, null);
    }

    private static CandidateSearchCriteria location(String location) {
        return new CandidateSearchCriteria(null, null, location, null, null, null);
    }

    private static CandidateSearchCriteria skills(String... skills) {
        return new CandidateSearchCriteria(null, null, null, List.of(skills), null, null);
    }

    private static Candidate candidate(String firstName, String lastName, String email, String location,
                                       String title, int years, CandidateStatus status, String... skills) {
        Candidate candidate = TestCandidates.candidate(firstName, lastName, email);
        candidate.setLocation(location);
        candidate.setCurrentTitle(title);
        candidate.setYearsOfExperience(years);
        candidate.setStatus(status);
        candidate.setSkills(Set.of(skills));
        return candidate;
    }
}
