package com.rajat.candidates.exception;

import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.MismatchedInputException;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Turns every error into an RFC 9457 "problem details" JSON response, so clients always get
 * the same shape: type, title, status, detail (plus "errors" for validation failures).
 * Internal details such as stack traces, SQL or class names are never sent to the client.
 * <p>
 * Standard Spring MVC errors (unknown URL, wrong HTTP method, unsupported media type, ...) are
 * already handled by the parent class; the overrides below only make some messages clearer.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final String EMAIL_UNIQUE_CONSTRAINT = "uk_candidates_email";

    @ExceptionHandler(CandidateNotFoundException.class)
    public ProblemDetail handleNotFound(CandidateNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Candidate not found", ex.getMessage());
    }

    @ExceptionHandler(DuplicateEmailException.class)
    public ProblemDetail handleDuplicateEmail(DuplicateEmailException ex) {
        return problem(HttpStatus.CONFLICT, "Duplicate email", ex.getMessage());
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ProblemDetail handleInvalidRequest(InvalidRequestException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", ex.getMessage());
    }

    /**
     * The database rejected a write. Validation runs first, so in practice this is two requests
     * racing to use the same email: both pass the service check, the UNIQUE constraint stops one.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        String constraint = ex.getCause() instanceof ConstraintViolationException violation
                ? violation.getConstraintName() : null;
        log.warn("Database constraint violated: {}", constraint);
        if (EMAIL_UNIQUE_CONSTRAINT.equals(constraint)) {
            return problem(HttpStatus.CONFLICT, "Duplicate email", "A candidate with this email already exists");
        }
        return problem(HttpStatus.CONFLICT, "Data conflict", "The request conflicts with existing data");
    }

    /** Raised by @Version when two transactions update the same candidate at the same time. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleConcurrentUpdate(OptimisticLockingFailureException ex) {
        log.warn("Concurrent update detected: {}", ex.getClass().getSimpleName());
        return problem(HttpStatus.CONFLICT, "Concurrent update",
                "The candidate was changed by another request. Reload it and try again.");
    }

    /** Anything unexpected: log the full stack trace for us, send a generic message to the client. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error",
                "Something went wrong. Quote the X-Request-Id response header when reporting this.");
    }

    /** Bean Validation failures on a request body or on search parameters: list every bad field. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> Map.of("field", error.getField(), "message", messageFor(error)))
                .toList();
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "Validation failed", "One or more fields are invalid");
        body.setProperty("errors", errors);
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    /** Missing or malformed JSON body, or a JSON value of the wrong type (for example an unknown status). */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String detail = "Request body is missing or is not valid JSON";
        if (ex.getCause() instanceof MismatchedInputException mismatch && !mismatch.getPath().isEmpty()) {
            detail = "Invalid value for field '" + fieldPath(mismatch) + "'" + allowedValuesHint(mismatch.getTargetType());
        }
        return handleExceptionInternal(ex, problem(HttpStatus.BAD_REQUEST, "Malformed request", detail),
                headers, status, request);
    }

    /** A path or query value of the wrong type, for example /api/v1/candidates/abc. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String name = ex instanceof MethodArgumentTypeMismatchException argument ? argument.getName() : ex.getPropertyName();
        String detail = "Invalid value for '" + name + "'" + allowedValuesHint(ex.getRequiredType());
        return handleExceptionInternal(ex, problem(HttpStatus.BAD_REQUEST, "Invalid parameter", detail),
                headers, status, request);
    }

    private static String messageFor(FieldError error) {
        if (error.isBindingFailure()) {
            Class<?> type = error.contains(TypeMismatchException.class)
                    ? error.unwrap(TypeMismatchException.class).getRequiredType() : null;
            return "has an invalid value" + allowedValuesHint(type);
        }
        return error.getDefaultMessage();
    }

    private static String fieldPath(JacksonException ex) {
        return ex.getPath().stream()
                .map(JacksonException.Reference::getPropertyName)
                .filter(Objects::nonNull)
                .collect(Collectors.joining("."));
    }

    /** For enum fields, tell the client which values are accepted. */
    private static String allowedValuesHint(Class<?> type) {
        if (type == null || !type.isEnum()) {
            return "";
        }
        return ". Allowed values: " + Arrays.stream(type.getEnumConstants())
                .map(Object::toString)
                .collect(Collectors.joining(", "));
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
