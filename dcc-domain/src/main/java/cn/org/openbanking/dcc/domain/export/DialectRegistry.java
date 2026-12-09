package cn.org.openbanking.dcc.domain.export;

import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** ADR-0011: the single runtime source of truth for supported SQL dialects. */
public final class DialectRegistry {

    private final TreeMap<String, SqlDialect> dialects = new TreeMap<>();

    public DialectRegistry(List<SqlDialect> implementations) {
        if (implementations == null || implementations.isEmpty()) {
            throw new IllegalStateException("At least one SqlDialect implementation is required");
        }
        for (SqlDialect dialect : implementations) {
            Objects.requireNonNull(dialect, "dialect");
            String code = normalized(dialect.code());
            SqlDialect previous = dialects.putIfAbsent(code, dialect);
            if (previous != null) {
                throw new IllegalStateException("Duplicate SqlDialect code: " + code);
            }
        }
    }

    /** Resolves a code case-insensitively; unknown codes carry the supported list in details. */
    public SqlDialect require(String code) {
        SqlDialect dialect = code == null ? null : dialects.get(normalized(code));
        if (dialect == null) {
            throw new ValidationFailedException("dialect is not supported: " + code,
                    Map.of("violations", List.of("dialect"), "supported", List.copyOf(dialects.keySet())));
        }
        return dialect;
    }

    /** Dialects ordered by code, so catalog output is deterministic. */
    public List<SqlDialect> all() {
        return List.copyOf(dialects.values());
    }

    private static String normalized(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("dialect code is required");
        }
        return code.trim().toUpperCase(Locale.ROOT);
    }
}
