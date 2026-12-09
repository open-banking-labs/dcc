package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.client.ErrorResponse;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import jakarta.persistence.OptimisticLockException;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;
import java.util.UUID;

/** Maps every domain error to the single contract body: code, message, details, traceId. */
@RestControllerAdvice
public final class ApiExceptionHandler {

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<ErrorResponse> domain(DomainException error) {
        return body(error.errorCode(), error.getMessage(), error.details());
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> badRequest(Exception error) {
        return body(ErrorCode.VALIDATION_FAILED, error.getMessage(),
                Map.of("message", error.getMessage() == null ? "" : error.getMessage()));
    }

    @ExceptionHandler({OptimisticLockException.class, ObjectOptimisticLockingFailureException.class})
    public ResponseEntity<ErrorResponse> optimisticLock(Exception error) {
        String message = error.getMessage() == null || error.getMessage().isBlank()
                ? "Concurrent modification detected" : error.getMessage();
        return body(ErrorCode.CONFLICT, message, Map.of("message", message));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> unexpected(Exception error) {
        return body(ErrorCode.GENERATION_FAILED, error.getMessage() == null ? "unexpected error" : error.getMessage(),
                Map.of("message", String.valueOf(error.getMessage())));
    }

    private ResponseEntity<ErrorResponse> body(ErrorCode code, String message, Map<String, Object> details) {
        String traceId = MDC.get("traceId");
        ErrorResponse response = new ErrorResponse(code.name(), message, details,
                traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId);
        return ResponseEntity.status(status(code)).body(response);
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
            case GENERATION_FAILED -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
