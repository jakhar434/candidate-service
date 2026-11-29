package com.rajat.candidates.support;

import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.model.CandidateStatus;

import java.util.Set;

/** Builds valid candidates for tests; each test changes only the fields it cares about. */
public final class TestCandidates {

    private TestCandidates() {
    }

    public static Candidate candidate(String firstName, String lastName, String email) {
        Candidate candidate = new Candidate();
        candidate.setFirstName(firstName);
        candidate.setLastName(lastName);
        candidate.setEmail(email);
        candidate.setPhone("+91 98765 43210");
        candidate.setLocation("Bengaluru");
        candidate.setCurrentTitle("Software Engineer");
        candidate.setYearsOfExperience(3);
        candidate.setStatus(CandidateStatus.NEW);
        candidate.setSkills(Set.of("java", "spring"));
        return candidate;
    }
}
