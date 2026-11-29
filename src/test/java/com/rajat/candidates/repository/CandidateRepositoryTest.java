package com.rajat.candidates.repository;

import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.support.EmbeddedPostgresSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Set;

import static com.rajat.candidates.support.TestCandidates.candidate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs against real PostgreSQL with the Flyway schema. Because ddl-auto is 'validate',
 * this class also proves that the entity mapping matches the migration.
 * Each test runs in a transaction that is rolled back afterwards.
 */
@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CandidateRepositoryTest extends EmbeddedPostgresSupport {

    @Autowired
    private CandidateRepository repository;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void startFromEmptyTable() {
        repository.deleteAll();
    }

    @Test
    void savesCandidateWithSkillsTimestampsAndVersion() {
        Candidate saved = repository.saveAndFlush(candidate("Asha", "Rao", "asha@example.com"));
        entityManager.clear(); // force a real database read below

        Candidate loaded = repository.findById(saved.getId()).orElseThrow();

        assertThat(loaded.getFirstName()).isEqualTo("Asha");
        assertThat(loaded.getSkills()).containsExactlyInAnyOrder("java", "spring");
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();
        assertThat(loaded.getVersion()).isZero();
    }

    @Test
    void updateIncrementsVersion() {
        Candidate saved = repository.saveAndFlush(candidate("Asha", "Rao", "asha@example.com"));

        saved.setCurrentTitle("Senior Software Engineer");
        Candidate updated = repository.saveAndFlush(saved);

        assertThat(updated.getVersion()).isEqualTo(1L);
    }

    @Test
    void databaseRejectsDuplicateEmail() {
        repository.saveAndFlush(candidate("Asha", "Rao", "asha@example.com"));

        Candidate sameEmail = candidate("Another", "Person", "asha@example.com");

        assertThatThrownBy(() -> repository.saveAndFlush(sameEmail))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsExperienceOutsideAllowedRange() {
        Candidate candidate = candidate("Asha", "Rao", "asha@example.com");
        candidate.setYearsOfExperience(60);

        assertThatThrownBy(() -> repository.saveAndFlush(candidate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void existsByEmailAndIdNotIgnoresTheCandidateItself() {
        Candidate asha = repository.saveAndFlush(candidate("Asha", "Rao", "asha@example.com"));
        Candidate ravi = repository.saveAndFlush(candidate("Ravi", "Kumar", "ravi@example.com"));

        assertThat(repository.existsByEmailAndIdNot("asha@example.com", asha.getId())).isFalse();
        assertThat(repository.existsByEmailAndIdNot("asha@example.com", ravi.getId())).isTrue();
    }

    @Test
    void deletingCandidateAlsoDeletesSkills() {
        Candidate saved = repository.saveAndFlush(candidate("Asha", "Rao", "asha@example.com"));

        repository.delete(saved);
        repository.flush();

        Number remainingSkills = (Number) entityManager
                .createNativeQuery("SELECT COUNT(*) FROM candidate_skills WHERE candidate_id = :id")
                .setParameter("id", saved.getId())
                .getSingleResult();
        assertThat(remainingSkills.longValue()).isZero();
    }

    @Test
    void replacingSkillsUpdatesTheSkillsTable() {
        Candidate saved = repository.saveAndFlush(candidate("Asha", "Rao", "asha@example.com"));

        saved.setSkills(Set.of("python"));
        repository.saveAndFlush(saved);
        entityManager.clear();

        assertThat(repository.findById(saved.getId()).orElseThrow().getSkills()).containsExactly("python");
    }
}
