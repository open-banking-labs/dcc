package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.client.ErrorResponse;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import jakarta.persistence.OptimisticLockException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;
import java.util.UUID;

/** Maps every domain error to the single contract body: code, message, details, traceId. */
@RestControllerAdvice
public final class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<ErrorResponse> domain(DomainException error) {
        return body(error.errorCode(), error.getMessage(), error.details());
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> badRequest(Exception error) {
        String message = error.getMessage() == null ? "Invalid request" : error.getMessage();
        return body(ErrorCode.VALIDATION_FAILED, message, Map.of("message", message));
    }

    /** Unique or foreign-key violations are reported as a duplicate code without exposing SQL. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> dataIntegrity(DataIntegrityViolationException error) {
        return body(ErrorCode.CODE_DUPLICATE, "Data conflicts with existing records", Map.of());
    }

    /** Spring's static-resource handler reports an unknown path as a missing resource. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> noResource(NoResourceFoundException error) {
        return body(ErrorCode.NOT_FOUND, "Resource not found", Map.of());
    }

    @ExceptionHandler({OptimisticLockException.class, ObjectOptimisticLockingFailureException.class})
    public ResponseEntity<ErrorResponse> optimisticLock(Exception error) {
        String message = error.getMessage() == null || error.getMessage().isBlank()
                ? "Concurrent modification detected" : error.getMessage();
        return body(ErrorCode.CONFLICT, message, Map.of("message", message));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> unexpected(Exception error) {
        String traceId = traceId();
        log.error("Unexpected error [traceId={}]", traceId, error);
        return body(ErrorCode.INTERNAL_ERROR, "internal error", Map.of("traceId", traceId), traceId);
    }

    private ResponseEntity<ErrorResponse> body(ErrorCode code, String message, Map<String, Object> details) {
        return body(code, message, details, traceId());
    }

    private ResponseEntity<ErrorResponse> body(ErrorCode code, String message, Map<String, Object> details,
                                               String traceId) {
        ErrorResponse response = new ErrorResponse(code.name(), message, details, traceId);
        return ResponseEntity.status(status(code)).body(response);
    }

    private static String traceId() {
        String traceId = MDC.get("traceId");
        return traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId;
    }

    private static HttpStatus status(ErrorCode code) {
        return switch (code) {
            case VALIDATION_FAILED -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CODE_DUPLICATE, CONFLICT, CONCEPT_REFERENCED, DICTIONARY_REFERENCED,
                    BREAKING_REQUIRES_APPROVAL, APPROVAL_PENDING, TARGET_DUPLICATE, DRIFT_DETECTED ->
                    HttpStatus.CONFLICT;
            case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN, TENANT_INACTIVE -> HttpStatus.FORBIDDEN;
            case QUOTA_EXCEEDED, RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
            case DICTIONARY_TYPE_INVALID, FIELD_DICTIONARY_MISSING, CONSTRAINT_LOOSER, SENSITIVITY_LOWERED,
                    MASKING_MISSING, EXTENDS_CYCLE, IDENTITY_AMBIGUOUS, FIELD_CODE_IMMUTABLE,
                    IDENTITY_FIELD_INVALID, FIELD_TYPE_AMBIGUOUS, REQUIRED_FIELD_UNMAPPED,
                    TARGET_TYPE_NARROWED, FK_TARGET_MISSING -> HttpStatus.UNPROCESSABLE_ENTITY;
            case ARTIFACT_READ_ONLY -> HttpStatus.METHOD_NOT_ALLOWED;
            case GENERATION_FAILED, INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
