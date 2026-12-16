package com.ledgercore.common.exception;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every error into an RFC 7807 {@link ProblemDetail} (decision D13) with two extra fields:
 * <ul>
 *   <li>{@code code}: a stable, machine-readable error code the frontend can switch on;</li>
 *   <li>{@code traceId}: lets support match a client's error to the server log line.</li>
 * </ul>
 * Extends {@link ResponseEntityExceptionHandler} so Spring MVC's own errors (malformed JSON,
 * unsupported media type, 404 for unknown paths, ...) get the same shape.
 * Stack traces and exception messages of unexpected errors are never sent to the client.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    static final String CONCURRENT_MODIFICATION = "CONCURRENT_MODIFICATION";

    /** Our own expected errors: 404, 409, 422. Their messages are written to be client-safe. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> handleApiException(ApiException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
        problem.setProperty("code", ex.getCode());
        problem.setProperty("traceId", traceId());
        return ResponseEntity.status(ex.getStatus()).body(problem);
    }

    /**
     * Optimistic lock failure ({@code @Version}): someone else changed the row since we read it.
     * Safe for the client to re-read and retry.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ProblemDetail> handleOptimisticLock(OptimisticLockingFailureException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "The resource was modified concurrently. Reload it and try again.");
        problem.setProperty("code", CONCURRENT_MODIFICATION);
        problem.setProperty("traceId", traceId());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }

    /** Anything unexpected → generic 500. The real cause goes to the log, never to the client. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
        String traceId = traceId();
        log.error("Unhandled exception [traceId={}]", traceId, ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
        problem.setProperty("code", INTERNAL_ERROR);
        problem.setProperty("traceId", traceId);
        return ResponseEntity.internalServerError().body(problem);
    }

    /** Bean Validation failures on a {@code @Valid @RequestBody} → 400 with one entry per field. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed.");
        problem.setProperty("code", VALIDATION_FAILED);
        problem.setProperty("errors", fieldErrors(ex.getBindingResult().getFieldErrors()));
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    /**
     * Method-parameter validation ({@code @Pattern} on a header, {@code @Max} on a query parameter, and
     * a {@code @Valid} body when it sits next to such constraints) → 400 {@code VALIDATION_FAILED},
     * with one entry per failing parameter or body field, like {@link #handleMethodArgumentNotValid}.
     */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            if (result instanceof org.springframework.validation.method.ParameterErrors parameterErrors) {
                errors.addAll(fieldErrors(parameterErrors.getFieldErrors()));
                return;
            }
            RequestHeader header = result.getMethodParameter().getParameterAnnotation(RequestHeader.class);
            String name = header != null && !header.value().isEmpty()
                    ? header.value()
                    : String.valueOf(result.getMethodParameter().getParameterName());
            result.getResolvableErrors().forEach(error -> errors.add(Map.of(
                    "field", name,
                    "message", error.getDefaultMessage() == null ? "is invalid" : error.getDefaultMessage())));
        });
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed.");
        problem.setProperty("code", VALIDATION_FAILED);
        problem.setProperty("errors", errors);
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    /**
     * The last step of every response the parent class builds, AFTER it has filled in a missing body
     * from the exception (it passes {@code null} to {@code handleExceptionInternal} for many errors,
     * e.g. method validation). So this is the one place that reliably adds {@code code} (when
     * missing) and {@code traceId} to framework-generated errors.
     */
    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem) {
            Map<String, Object> props = problem.getProperties();
            if (props == null || !props.containsKey("code")) {
                problem.setProperty("code", defaultCode(statusCode));
            }
            problem.setProperty("traceId", traceId());
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private static List<Map<String, String>> fieldErrors(List<FieldError> errors) {
        return errors.stream()
                .map(e -> Map.of(
                        "field", e.getField(),
                        "message", e.getDefaultMessage() == null ? "is invalid" : e.getDefaultMessage()))
                .toList();
    }

    private static String defaultCode(HttpStatusCode status) {
        HttpStatus resolved = HttpStatus.resolve(status.value());
        return resolved == null ? "HTTP_" + status.value() : resolved.name();
    }

    /** Uses the tracing ID from the logging context when one exists (Micrometer Tracing), else a fresh one. */
    private static String traceId() {
        String fromMdc = MDC.get("traceId");
        return fromMdc != null ? fromMdc : UUID.randomUUID().toString();
    }
}
