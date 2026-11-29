package com.rajat.candidates;

import com.rajat.candidates.repository.CandidateRepository;
import com.rajat.candidates.support.EmbeddedPostgresSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end test: the whole application (real security, real PostgreSQL, Flyway migrations)
 * exercised over HTTP through MockMvc. Users come from application-test.yml.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CandidateApiIntegrationTest extends EmbeddedPostgresSupport {

    private static final String BASE_URL = "/api/v1/candidates";
    private static final RequestPostProcessor ADMIN = httpBasic("test-admin", "test-admin-pass");
    private static final RequestPostProcessor VIEWER = httpBasic("test-viewer", "test-viewer-pass");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CandidateRepository repository;

    @AfterEach
    void deleteTestData() {
        repository.deleteAll();
    }

    @Test
    void candidateLifecycle() throws Exception {
        // Create (admin)
        String location = mockMvc.perform(post(BASE_URL).with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content(body("Asha@Example.com", "NEW")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("asha@example.com"))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn().getResponse().getHeader("Location");

        // Read (viewer)
        mockMvc.perform(get(location).with(VIEWER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skills[0]").value("java"));

        // Search with several filters (viewer)
        mockMvc.perform(get(BASE_URL).with(VIEWER)
                        .param("q", "ASHA").param("location", "bengaluru").param("skills", "java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // Same email in different case is a duplicate
        mockMvc.perform(post(BASE_URL).with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content(body("ASHA@example.com", "NEW")))
                .andExpect(status().isConflict());

        // Full update (admin): version goes up
        mockMvc.perform(put(location).with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content(body("asha@example.com", "INTERVIEWING")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INTERVIEWING"))
                .andExpect(jsonPath("$.version").value(1));

        // Delete (admin), then it is gone
        mockMvc.perform(delete(location).with(ADMIN)).andExpect(status().isNoContent());
        mockMvc.perform(get(location).with(VIEWER)).andExpect(status().isNotFound());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mockMvc.perform(get(BASE_URL).with(httpBasic("test-admin", "wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void apiDocumentationIsPublic() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/api/v1/candidates")));
    }

    private static String body(String email, String status) {
        return """
                {
                  "firstName": "Asha",
                  "lastName": "Rao",
                  "email": "%s",
                  "location": "Bengaluru",
                  "currentTitle": "Backend Engineer",
                  "yearsOfExperience": 5,
                  "skills": ["Java", "Spring"],
                  "status": "%s"
                }
                """.formatted(email, status);
    }
}
