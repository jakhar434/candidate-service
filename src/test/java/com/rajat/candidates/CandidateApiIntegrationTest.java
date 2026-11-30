package com.rajat.candidates;

import com.rajat.candidates.repository.CandidateRepository;
import com.rajat.candidates.support.EmbeddedPostgresSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end test: the whole application with a real PostgreSQL, called over HTTP.
 * It proves that the controller, service, repository, Flyway schema and error handling work together.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CandidateApiIntegrationTest extends EmbeddedPostgresSupport {

    private static final String BASE_URL = "/api/v1/candidates";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CandidateRepository repository;

    @AfterEach
    void deleteTestData() {
        repository.deleteAll();
    }

    @Test
    void createReadSearchUpdateDelete() throws Exception {
        // Create: the email is stored in lowercase
        String url = mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Asha@Example.com", "NEW", "Java")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("asha@example.com"))
                .andReturn().getResponse().getHeader("Location");

        // Read
        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skills[0]").value("java"));

        // Search with several filters at once
        mockMvc.perform(get(BASE_URL).param("q", "ASHA").param("location", "bengaluru")
                        .param("skill", "java").param("minExperience", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // A filter that does not match returns nothing
        mockMvc.perform(get(BASE_URL).param("skill", "python"))
                .andExpect(jsonPath("$.totalElements").value(0));

        // The same email again is rejected, even in a different case
        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON)
                        .content(body("ASHA@example.com", "NEW", "java")))
                .andExpect(status().isConflict());

        // Update: status and skills are replaced
        mockMvc.perform(put(url).contentType(MediaType.APPLICATION_JSON)
                        .content(body("asha@example.com", "INTERVIEWING", "kafka")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INTERVIEWING"))
                .andExpect(jsonPath("$.skills[0]").value("kafka"));

        // Delete, then the candidate is gone
        mockMvc.perform(delete(url)).andExpect(status().isNoContent());
        mockMvc.perform(get(url)).andExpect(status().isNotFound());
    }

    private static String body(String email, String status, String skill) {
        return """
                {
                  "firstName": "Asha",
                  "lastName": "Rao",
                  "email": "%s",
                  "location": "Bengaluru",
                  "yearsOfExperience": 5,
                  "skills": ["%s"],
                  "status": "%s"
                }
                """.formatted(email, skill, status);
    }
}
