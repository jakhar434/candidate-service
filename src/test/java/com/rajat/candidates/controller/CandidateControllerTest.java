package com.rajat.candidates.controller;

import com.rajat.candidates.dto.CandidateResponse;
import com.rajat.candidates.dto.PageResponse;
import com.rajat.candidates.exception.CandidateNotFoundException;
import com.rajat.candidates.exception.DuplicateEmailException;
import com.rajat.candidates.service.CandidateService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static com.rajat.candidates.model.CandidateStatus.NEW;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests the web layer only: URLs, validation, status codes and error bodies.
 * The service is a mock, so no database is involved.
 */
@WebMvcTest(CandidateController.class)
class CandidateControllerTest {

    private static final String BASE_URL = "/api/v1/candidates";

    private static final String VALID_BODY = """
            {
              "firstName": "Asha",
              "lastName": "Rao",
              "email": "asha@example.com",
              "phone": "+91 98765 43210",
              "location": "Bengaluru",
              "yearsOfExperience": 5,
              "skills": ["java", "spring"],
              "status": "NEW"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CandidateService service;

    @Test
    void createReturns201WithLocationHeader() throws Exception {
        when(service.create(any())).thenReturn(response(42L));

        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/candidates/42"))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.skills[0]").value("java"));
    }

    @Test
    void createWithInvalidFieldsReturns400AndNamesEachField() throws Exception {
        String invalidBody = """
                { "firstName": "", "lastName": "Rao", "email": "not-an-email", "yearsOfExperience": 99, "status": "NEW" }
                """;

        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Validation failed"))
                .andExpect(jsonPath("$.errors.firstName").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.yearsOfExperience").exists());
        verifyNoInteractions(service);
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content("{ \"firstName\": "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownStatusInBodyReturns400() throws Exception {
        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY.replace("\"NEW\"", "\"HIRING\"")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateEmailReturns409() throws Exception {
        when(service.create(any())).thenThrow(new DuplicateEmailException());

        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A candidate with this email already exists"));
    }

    @Test
    void duplicateCaughtByTheDatabaseAlsoReturns409() throws Exception {
        when(service.create(any())).thenThrow(new DataIntegrityViolationException("duplicate key"));

        mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict());
    }

    @Test
    void getReturnsTheCandidate() throws Exception {
        when(service.get(42L)).thenReturn(response(42L));

        mockMvc.perform(get(BASE_URL + "/42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("asha@example.com"));
    }

    @Test
    void getUnknownIdReturns404() throws Exception {
        when(service.get(99L)).thenThrow(new CandidateNotFoundException(99L));

        mockMvc.perform(get(BASE_URL + "/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Candidate with id 99 was not found"));
    }

    @Test
    void updateReturns200() throws Exception {
        when(service.update(eq(42L), any())).thenReturn(response(42L));

        mockMvc.perform(put(BASE_URL + "/42").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42));
    }

    @Test
    void deleteReturns204() throws Exception {
        mockMvc.perform(delete(BASE_URL + "/42")).andExpect(status().isNoContent());

        verify(service).delete(42L);
    }

    @Test
    void deleteUnknownIdReturns404() throws Exception {
        doThrow(new CandidateNotFoundException(99L)).when(service).delete(99L);

        mockMvc.perform(delete(BASE_URL + "/99")).andExpect(status().isNotFound());
    }

    @Test
    void searchPassesEveryFilterToTheService() throws Exception {
        when(service.search("asha", NEW, "Pune", "java", 2, 8, 1, 5))
                .thenReturn(new PageResponse<>(List.of(response(42L)), 1, 5, 6, 2));

        mockMvc.perform(get(BASE_URL).param("q", "asha").param("status", "NEW").param("location", "Pune")
                        .param("skill", "java").param("minExperience", "2").param("maxExperience", "8")
                        .param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(42))
                .andExpect(jsonPath("$.totalElements").value(6));
    }

    @Test
    void searchWithoutParametersUsesFirstPageOfTwenty() throws Exception {
        mockMvc.perform(get(BASE_URL)).andExpect(status().isOk());

        verify(service).search(null, null, null, null, null, null, 0, 20);
    }

    @Test
    void searchWithUnknownStatusReturns400() throws Exception {
        mockMvc.perform(get(BASE_URL).param("status", "HIRING")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void unexpectedErrorReturns500WithoutInternalDetails() throws Exception {
        when(service.get(1L)).thenThrow(new IllegalStateException("connection to db-host-17 failed"));

        mockMvc.perform(get(BASE_URL + "/1"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("Something went wrong"))
                .andExpect(content().string(not(containsString("db-host-17"))));
    }

    private static CandidateResponse response(Long id) {
        Instant now = Instant.parse("2026-01-01T10:00:00Z");
        return new CandidateResponse(id, "Asha", "Rao", "asha@example.com", "+91 98765 43210",
                "Bengaluru", 5, Set.of("java"), NEW, now, now);
    }
}
