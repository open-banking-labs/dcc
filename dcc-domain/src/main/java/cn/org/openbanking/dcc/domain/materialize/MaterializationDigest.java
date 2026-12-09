package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.ContentHash;

import java.util.Comparator;
import java.util.Objects;

/**
 * Canonical hash of the whole L3 projection.
 *
 * <p>Every attribute that shapes the generated carrier is part of the payload: identity
 * (entity/version/application), target, dialect, placement and each mapping's target column,
 * length, precision, scale, masking and nullability. Fields are sorted by {@code fieldCode} so a
 * request that lists mappings in a different order produces the same digest. The aggregate id is
 * deliberately excluded: re-materializing the same projection must not look like drift.
 *
 * <p>Persistence ({@code materialization.content_hash}), artifacts and drift detection all use this
 * one algorithm. The entity snapshot hash ({@code model@sha256}) is a separate L2 concern and is not
 * affected.
 */
public final class MaterializationDigest {

    private MaterializationDigest() {
    }

    /** Returns the canonical {@code sha256:<hex>} fingerprint of the projection. */
    public static String of(Materialization materialization) {
        Objects.requireNonNull(materialization, "materialization");
        return "sha256:" + ContentHash.sha256(canonical(materialization));
    }

    /** Stable, length-prefixed text form; safe for arbitrary names and omission reasons. */
    public static String canonical(Materialization materialization) {
        Objects.requireNonNull(materialization, "materialization");
        StringBuilder canonical = new StringBuilder();
        field(canonical, "entityCode", materialization.entityCode().value());
        field(canonical, "entityVersion", materialization.entityVersion());
        field(canonical, "applicationCode", materialization.applicationCode().value());
        field(canonical, "targetKind", materialization.targetKind().name());
        field(canonical, "targetName", materialization.targetName());
        field(canonical, "dialectCode", materialization.dialectCode());
        placement(canonical, materialization.placement());
        materialization.fieldMappings().stream()
                .sorted(Comparator.comparing(mapping -> mapping.fieldCode().value()))
                .forEach(mapping -> mapping(canonical, mapping));
        materialization.omittedFields().stream()
                .sorted(Comparator.comparing(omission -> omission.fieldCode().value()))
                .forEach(omission -> {
                    field(canonical, "omitted.fieldCode", omission.fieldCode().value());
                    field(canonical, "omitted.reason", omission.reason());
                });
        return canonical.toString();
    }

    private static void mapping(StringBuilder canonical, FieldMapping mapping) {
        field(canonical, "mapping.fieldCode", mapping.fieldCode().value());
        field(canonical, "mapping.targetField", mapping.targetField());
        field(canonical, "mapping.length", mapping.length());
        field(canonical, "mapping.precision", mapping.precision());
        field(canonical, "mapping.scale", mapping.scale());
        field(canonical, "mapping.masking", mapping.masking().name());
        field(canonical, "mapping.nullable", mapping.nullable());
    }

    private static void placement(StringBuilder canonical, TablePlacement placement) {
        if (placement == null) {
            field(canonical, "placement", null);
            return;
        }
        field(canonical, "placement.present", true);
        Sharding sharding = placement.sharding();
        if (sharding == null) {
            field(canonical, "placement.sharding", null);
        } else {
            field(canonical, "placement.sharding.databaseCount", sharding.databaseCount());
            field(canonical, "placement.sharding.tableCountPerDatabase", sharding.tableCountPerDatabase());
            field(canonical, "placement.sharding.keyField", sharding.keyField().value());
            field(canonical, "placement.sharding.namePattern", sharding.namePattern());
        }
        Partitioning partitioning = placement.partitioning();
        if (partitioning == null) {
            field(canonical, "placement.partitioning", null);
        } else {
            field(canonical, "placement.partitioning.keyField", partitioning.keyField().value());
            field(canonical, "placement.partitioning.type", partitioning.type().name());
            field(canonical, "placement.partitioning.count", partitioning.count());
            field(canonical, "placement.partitioning.interval", partitioning.interval());
            for (String value : partitioning.values()) {
                field(canonical, "placement.partitioning.value", value);
            }
        }
    }

    /** Length prefix makes the encoding unambiguous even when a value contains separators or newlines. */
    private static void field(StringBuilder canonical, String name, Object value) {
        canonical.append(name).append('=');
        if (value == null) {
            canonical.append("null\n");
            return;
        }
        String text = String.valueOf(value);
        canonical.append(text.length()).append(':').append(text).append('\n');
    }
}
