package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.List;
import java.util.regex.Pattern;

/** Native-partitioning contract. RANGE accepts explicit boundaries or an interval as its first boundary. */
public record Partitioning(Code keyField, PartitionType type, Integer count, String interval, List<String> values) {

    private static final Pattern DURATION = Pattern.compile("(?i)^\\s*\\d+\\s+(DAY|MONTH|YEAR|HOUR)\\s*$");

    public static Partitioning hash(Code keyField, int count) {
        return new Partitioning(keyField, PartitionType.HASH, count, null, List.of());
    }

    public static Partitioning range(Code keyField, String interval, List<String> boundaries) {
        return new Partitioning(keyField, PartitionType.RANGE, null, interval, boundaries);
    }

    public static Partitioning list(Code keyField, List<String> values) {
        return new Partitioning(keyField, PartitionType.LIST, null, null, values);
    }

    public Partitioning {
        if (keyField == null) {
            throw new ValidationFailedException("keyField is required", "placement.partitioning.keyField");
        }
        if (type == null) {
            throw new ValidationFailedException("type is required", "placement.partitioning.type");
        }
        if (type == PartitionType.HASH && (count == null || count < 1)) {
            throw new ValidationFailedException("HASH partitioning requires a positive count",
                    "placement.partitioning.count");
        }
        if (type == PartitionType.RANGE && (interval == null || interval.isBlank())) {
            throw new ValidationFailedException("RANGE partitioning requires an interval",
                    "placement.partitioning.interval");
        }
        if (type == PartitionType.LIST && (values == null || values.isEmpty())) {
            throw new ValidationFailedException("LIST partitioning requires values", "placement.partitioning.values");
        }
        if (values != null && values.stream().anyMatch(value -> value == null || value.isBlank())) {
            throw new ValidationFailedException("Partition values must not be blank", "placement.partitioning.values");
        }
        values = values == null ? List.of() : List.copyOf(values);
        interval = interval == null || interval.isBlank() ? null : interval.trim();
    }

    /** RANGE boundaries used by both initial DDL and incremental ALTER statements. */
    public List<String> rangeBoundaries() {
        if (!values.isEmpty()) {
            return values;
        }
        if (interval == null || DURATION.matcher(interval).matches()) {
            return List.of();
        }
        return List.of(interval);
    }
}
