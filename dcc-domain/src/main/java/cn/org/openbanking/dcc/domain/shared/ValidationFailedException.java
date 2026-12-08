package cn.org.openbanking.dcc.domain.shared;

import java.util.List;
import java.util.Map;

/** Malformed input that cannot be repaired by a domain-specific recovery. */
public final class ValidationFailedException extends DomainException {

    public ValidationFailedException(String message, String violation) {
        this(message, List.of(violation));
    }

    public ValidationFailedException(String message, List<String> violations) {
        super(ErrorCode.VALIDATION_FAILED, message, Map.of("violations", List.copyOf(violations)));
    }

    /** Structured violations, used by governance rules where each item is a map. */
    public ValidationFailedException(String message, Map<String, Object> details) {
        super(ErrorCode.VALIDATION_FAILED, message, Map.copyOf(details));
    }
}
