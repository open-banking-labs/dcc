package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Capability registry for metadata kinds. Built once from every handler of one operation;
 * duplicate kinds are a startup error, and a missing kind is a VALIDATION_FAILED with the
 * supported kinds attached.
 */
public final class HandlerRegistry<T extends MetadataKindHandler> {

    private final Map<MetadataKind, T> handlers;

    public HandlerRegistry(List<T> candidates) {
        Objects.requireNonNull(candidates, "handlers");
        Map<MetadataKind, T> registered = new EnumMap<>(MetadataKind.class);
        for (T handler : candidates) {
            MetadataKind kind = Objects.requireNonNull(handler.kind(), "handler.kind");
            T previous = registered.putIfAbsent(kind, handler);
            if (previous != null) {
                throw new ValidationFailedException("Duplicate kind handler: " + kind, "handler");
            }
        }
        this.handlers = Map.copyOf(registered);
    }

    public T require(MetadataKind kind) {
        T handler = handlers.get(kind);
        if (handler == null) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("violations", List.of("kind"));
            details.put("kind", String.valueOf(kind));
            details.put("supportedKinds", supportedKinds().stream().map(Enum::name).toList());
            throw new ValidationFailedException("No handler for kind: " + kind, details);
        }
        return handler;
    }

    public List<MetadataKind> supportedKinds() {
        return Arrays.stream(MetadataKind.values()).filter(handlers::containsKey).toList();
    }
}
