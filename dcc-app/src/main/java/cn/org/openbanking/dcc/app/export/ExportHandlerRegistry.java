package cn.org.openbanking.dcc.app.export;

import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportType;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Capability registry for exports. Built once from every {@link ExportHandler} bean; duplicate
 * (type, format) pairs are a startup error, and catalog/validation read only this registry.
 */
public final class ExportHandlerRegistry {

    private record Key(ExportType type, ExportFormat format) {
    }

    private final Map<Key, ExportHandler> handlers;

    public ExportHandlerRegistry(List<ExportHandler> candidates) {
        Objects.requireNonNull(candidates, "handlers");
        Map<Key, ExportHandler> registered = new LinkedHashMap<>();
        for (ExportHandler handler : candidates) {
            Key key = new Key(Objects.requireNonNull(handler.type(), "handler.type"),
                    Objects.requireNonNull(handler.format(), "handler.format"));
            ExportHandler previous = registered.putIfAbsent(key, handler);
            if (previous != null) {
                throw new ValidationFailedException("Duplicate export handler: " + key.type() + "/" + key.format(),
                        "handler");
            }
        }
        this.handlers = Map.copyOf(registered);
    }

    public ExportHandler require(ExportType type, ExportFormat format) {
        ExportHandler handler = handlers.get(new Key(type, format));
        if (handler == null) {
            throw new ValidationFailedException("No export handler for " + type + "/" + format, "format");
        }
        return handler;
    }

    public List<ExportType> types() {
        Set<ExportType> types = new LinkedHashSet<>();
        handlers.keySet().stream().sorted(Comparator.comparingInt((Key key) -> key.type().ordinal())
                .thenComparingInt(key -> key.format().ordinal())).forEach(key -> types.add(key.type()));
        return List.copyOf(types);
    }

    public List<ExportFormat> formats() {
        return sortedKeys().stream().map(Key::format).distinct().toList();
    }

    public List<ExportFormat> formats(ExportType type) {
        return sortedKeys().stream().filter(key -> key.type() == type).map(Key::format).toList();
    }

    public String templateCode(ExportType type) {
        return Objects.requireNonNull(type, "type").templateCode();
    }

    public String description(ExportType type) {
        return sortedKeys().stream()
                .filter(key -> key.type() == type)
                .map(key -> handlers.get(key).description())
                .findFirst().orElse("");
    }

    public boolean baselineSupported(ExportType type) {
        return sortedKeys().stream()
                .filter(key -> key.type() == type)
                .map(key -> handlers.get(key).baselineSupported())
                .findFirst().orElse(false);
    }

    private List<Key> sortedKeys() {
        return new ArrayList<>(handlers.keySet()).stream()
                .sorted(Comparator.comparingInt((Key key) -> key.type().ordinal())
                        .thenComparingInt(key -> key.format().ordinal()))
                .toList();
    }
}
