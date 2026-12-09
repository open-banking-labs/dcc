package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Immutable sharding coordinates; physical names are derived, never stored separately. */
public record Sharding(int databaseCount, int tableCountPerDatabase, Code keyField, String namePattern) {

    public static final String DEFAULT_NAME_PATTERN = "{base}_{db}_{table}";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]+)\\}");
    private static final Pattern PHYSICAL_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    public Sharding(int databaseCount, int tableCountPerDatabase, Code keyField) {
        this(databaseCount, tableCountPerDatabase, keyField, null);
    }

    public Sharding {
        if (databaseCount < 1) {
            throw new ValidationFailedException("databaseCount must be at least 1", "placement.sharding.databaseCount");
        }
        if (tableCountPerDatabase < 1) {
            throw new ValidationFailedException("tableCountPerDatabase must be at least 1",
                    "placement.sharding.tableCountPerDatabase");
        }
        if (keyField == null) {
            throw new ValidationFailedException("keyField is required", "placement.sharding.keyField");
        }
        String pattern = namePattern == null || namePattern.isBlank() ? DEFAULT_NAME_PATTERN : namePattern.trim();
        Matcher tokens = PLACEHOLDER.matcher(pattern);
        while (tokens.find()) {
            String token = tokens.group(1);
            if (!token.equals("base") && !token.equals("db") && !token.equals("table")) {
                throw new ValidationFailedException("Unsupported name pattern token: " + token,
                        "placement.sharding.namePattern");
            }
        }
        if (!PHYSICAL_NAME.matcher(pattern.replaceAll("\\{[^{}]+\\}", "x")).matches()) {
            throw new ValidationFailedException("Invalid name pattern: " + pattern,
                    "placement.sharding.namePattern");
        }
        namePattern = pattern;
    }

    /** Deterministic physical table name; the base is the logical target without its schema prefix. */
    public String physicalName(String base, int database, int table) {
        String name = namePattern.replace("{base}", base)
                .replace("{db}", String.valueOf(database))
                .replace("{table}", String.valueOf(table));
        if (!PHYSICAL_NAME.matcher(name).matches()) {
            throw new ValidationFailedException("Invalid physical table name: " + name,
                    "placement.sharding.namePattern");
        }
        return name;
    }
}
