package com.rajat.candidates.controller;

import com.rajat.candidates.config.RequestIdFilter;
import com.rajat.candidates.config.SecurityConfig;
import com.rajat.candidates.dto.CandidateResponse;
import com.rajat.candidates.dto.CandidateSearchCriteria;
import com.rajat.candidates.dto.PageResponse;
import com.rajat.candidates.exception.CandidateNotFoundException;
import com.rajat.candidates.exception.DuplicateEmailException;
import com.rajat.candidates.model.Candidate;
import com.rajat.candidates.model.CandidateStatus;
import com.rajat.candidates.service.CandidateService;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
 * Web layer only: request parsing, validation, status codes, error format and security rules.
 * The service is mocked, so no database is involved.
 */
@WebMvcTest(CandidateController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class CandidateControllerTest {

    private static final String BASE_URL = "/api/v1/candidates";

    private static final String VALID_BODY = """
            {
              "firstName": "Asha",
              "lastName": "Rao",
              "email": "asha@example.com",
              "phone": "+91 98765 43210",
              "location": "Bengaluru",
              "currentTitle": "Backend Engineer",
              "yearsOfExperience": 5,
              "skills": ["java", "spring"],
              "status": "NEW"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CandidateService service;

    @Nested
    @WithMockUser(roles = "ADMIN")
    class Create {

        @Test
        void returns201WithLocationHeaderAndBody() throws Exception {
            when(service.create(any())).thenReturn(response(42L));

            mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", endsWith("/api/v1/candidates/42")))
                    .andExpect(jsonPath("$.id").value(42))
                    .andExpect(jsonPath("$.skills[0]").value("java"))
                    .andExpect(jsonPath("$.createdAt").value("2026-01-01T10:00:00Z"));
        }

        @Test
        void invalidFieldsReturn400ListingEachField() throws Exception {
            String body = """
                    {"firstName": "", "lastName": "Rao", "email": "not-an-email",
                     "yearsOfExperience": 70, "status": "NEW"}
                    """;

            mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title").value("Validation failed"))
                    .andExpect(jsonPath("$.errors[*].field")
                            .value(containsInAnyOrder("firstName", "email", "yearsOfExperience")));
            verifyNoInteractions(service);
        }

        @Test
        void unknownStatusReturns400WithAllowedValues() throws Exception {
            String body = VALID_BODY.replace("\"NEW\"", "\"HIRING\"");

            mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(containsString("'status'")))
                    .andExpect(jsonPath("$.detail").value(containsString("NEW, SCREENING, INTERVIEWING")));
        }

        @Test
        void malformedJsonReturns400() throws Exception {
            mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content("{not json"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.title").value("Malformed request"));
        }

        @Test
        void duplicateEmailReturns409() throws Exception {
            when(service.create(any())).thenThrow(new DuplicateEmailException());

            mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.title").value("Duplicate email"));
        }
    }

    @Nested
    @WithMockUser(roles = "VIEWER")
    class Read {

        @Test
        void returnsCandidate() throws Exception {
            when(service.get(7L)).thenReturn(response(7L));

            mockMvc.perform(get(BASE_URL + "/7"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.email").value("asha@example.com"));
        }

        @Test
        void unknownIdReturns404ProblemDetail() throws Exception {
            when(service.get(99L)).thenThrow(new CandidateNotFoundException(99L));

            mockMvc.perform(get(BASE_URL + "/99"))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.detail").value("Candidate with id 99 was not found"));
        }

        @Test
        void nonNumericIdReturns400() throws Exception {
            mockMvc.perform(get(BASE_URL + "/abc"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Invalid value for 'id'"));
        }
    }

    @Nested
    @WithMockUser(roles = "VIEWER")
    class Search {

        @Test
        void passesFiltersAndPagingToService() throws Exception {
            when(service.search(any(), any())).thenReturn(new PageResponse<>(List.of(response(1L)), 1, 100, 1, 1));

            mockMvc.perform(get(BASE_URL)
                            .param("q", "asha")
                            .param("status", "INTERVIEWING")
                            .param("location", "Bengaluru")
                            .param("skills", "java,spring")
                            .param("minExperience", "2")
                            .param("maxExperience", "6")
                            .param("page", "1")
                            .param("size", "500")
                            .param("sort", "lastName,asc"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].id").value(1))
                    .andExpect(jsonPath("$.totalElements").value(1));

            ArgumentCaptor<CandidateSearchCriteria> criteria = ArgumentCaptor.forClass(CandidateSearchCriteria.class);
            ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
            verify(service).search(criteria.capture(), pageable.capture());
            assertThat(criteria.getValue()).isEqualTo(new CandidateSearchCriteria(
                    "asha", CandidateStatus.INTERVIEWING, "Bengaluru", List.of("java", "spring"), 2, 6));
            assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
            assertThat(pageable.getValue().getPageSize()).as("page size is capped at 100").isEqualTo(100);
            assertThat(pageable.getValue().getSort()).containsExactly(Sort.Order.asc("lastName"));
        }

        @Test
        void defaultsToNewestFirstWithPageSize20() throws Exception {
            when(service.search(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

            mockMvc.perform(get(BASE_URL)).andExpect(status().isOk());

            ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
            verify(service).search(any(), pageable.capture());
            assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
            assertThat(pageable.getValue().getSort()).containsExactly(Sort.Order.desc("createdAt"));
        }

        @Test
        void unknownStatusReturns400WithAllowedValues() throws Exception {
            mockMvc.perform(get(BASE_URL).param("status", "HIRING"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("status"))
                    .andExpect(jsonPath("$.errors[0].message").value(containsString("Allowed values: NEW")));
            verifyNoInteractions(service);
        }

        @Test
        void outOfRangeExperienceReturns400() throws Exception {
            mockMvc.perform(get(BASE_URL).param("minExperience", "-1"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("minExperience"));
            verifyNoInteractions(service);
        }
    }

    @Nested
    @WithMockUser(roles = "ADMIN")
    class UpdateAndDelete {

        @Test
        void updateReturns200WithUpdatedCandidate() throws Exception {
            when(service.update(eq(7L), any())).thenReturn(response(7L));

            mockMvc.perform(put(BASE_URL + "/7").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(7));
        }

        @Test
        void deleteReturns204() throws Exception {
            mockMvc.perform(delete(BASE_URL + "/7")).andExpect(status().isNoContent());

            verify(service).delete(7L);
        }
    }

    @Nested
    @WithMockUser(roles = "ADMIN")
    class ServerSideErrors {

        @Test
        void databaseUniqueViolationFromARaceReturns409() throws Exception {
            var violation = new ConstraintViolationException("duplicate key", new SQLException("duplicate key"),
                    "uk_candidates_email");
            when(service.create(any())).thenThrow(new DataIntegrityViolationException("insert failed", violation));

            mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.title").value("Duplicate email"));
        }

        @Test
        void concurrentUpdateReturns409() throws Exception {
            when(service.update(eq(7L), any()))
                    .thenThrow(new ObjectOptimisticLockingFailureException(Candidate.class, 7L));

            mockMvc.perform(put(BASE_URL + "/7").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.title").value("Concurrent update"));
        }

        @Test
        void unexpectedErrorReturns500WithoutLeakingInternals() throws Exception {
            when(service.get(7L)).thenThrow(new IllegalStateException("connection to db-host-17 failed"));

            mockMvc.perform(get(BASE_URL + "/7"))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.title").value("Internal error"))
                    .andExpect(content().string(not(containsString("db-host-17"))))
                    .andExpect(content().string(not(containsString("IllegalStateException"))));
        }
    }

    @Nested
    class Security {

        @Test
        void requestWithoutCredentialsReturns401() throws Exception {
            mockMvc.perform(get(BASE_URL))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().exists("WWW-Authenticate"))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title").value("Authentication required"))
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.instance").value(BASE_URL));
            verifyNoInteractions(service);
        }

        @Test
        @WithMockUser(roles = "VIEWER")
        void viewerCannotCreateUpdateOrDelete() throws Exception {
            mockMvc.perform(post(BASE_URL).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.title").value("Access denied"));
            mockMvc.perform(put(BASE_URL + "/7").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete(BASE_URL + "/7"))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(service);
        }
    }

    @Nested
    @WithMockUser(roles = "VIEWER")
    class RequestId {

        @Test
        void callerRequestIdIsEchoedBack() throws Exception {
            when(service.get(7L)).thenReturn(response(7L));

            mockMvc.perform(get(BASE_URL + "/7").header(RequestIdFilter.HEADER, "abc-123"))
                    .andExpect(header().string(RequestIdFilter.HEADER, "abc-123"));
        }

        @Test
        void unsafeRequestIdIsReplacedWithGeneratedOne() throws Exception {
            when(service.get(7L)).thenReturn(response(7L));

            mockMvc.perform(get(BASE_URL + "/7").header(RequestIdFilter.HEADER, "fake\nINFO injected log line"))
                    .andExpect(header().string(RequestIdFilter.HEADER, matchesPattern("[0-9a-f-]{36}")));
        }
    }

    private static CandidateResponse response(Long id) {
        Instant timestamp = Instant.parse("2026-01-01T10:00:00Z");
        return new CandidateResponse(id, "Asha", "Rao", "asha@example.com", "+91 98765 43210", "Bengaluru",
                "Backend Engineer", 5, List.of("java", "spring"), CandidateStatus.NEW, timestamp, timestamp, 0L);
    }
}
