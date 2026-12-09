package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Format -> handler registry. Duplicate formats fail fast; a missing one is VALIDATION_FAILED. */
@Component
public final class ArtifactFormatRegistry {

    private final EnumMap<Format, ArtifactFormatHandler> handlers = new EnumMap<>(Format.class);

    public ArtifactFormatRegistry(List<ArtifactFormatHandler> candidates) {
        Objects.requireNonNull(candidates, "handlers");
        for (ArtifactFormatHandler handler : candidates) {
            Format format = Objects.requireNonNull(handler.format(), "handler.format");
            if (handlers.putIfAbsent(format, handler) != null) {
                throw new ValidationFailedException("Duplicate artifact format handler: " + format, "handler");
            }
        }
    }

    public ArtifactFormatHandler require(Format format) {
        ArtifactFormatHandler handler = format == null ? null : handlers.get(format);
        if (handler == null) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("violations", List.of("format"));
            details.put("format", String.valueOf(format));
            details.put("supportedFormats", formats().stream().map(Enum::name).toList());
            throw new ValidationFailedException("No artifact format handler for " + format, details);
        }
        return handler;
    }

    /** Registered formats in enum order, so generateAll is deterministic. */
    public List<Format> formats() {
        return List.copyOf(handlers.keySet());
    }
}
