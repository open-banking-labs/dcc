package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DuplicateCodeException;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Immutable L3 aggregate: a frozen L2 version projected onto one application target. */
public final class Materialization {

    /** Legacy rows and requests without a dialect keep rendering PostgreSQL. */
    public static final String DEFAULT_DIALECT = "POSTGRESQL";

    private final UUID id;
    private final Code entityCode;
    private final SemVer entityVersion;
    private final Code applicationCode;
    private final TargetKind targetKind;
    private final String targetName;
    private final List<FieldMapping> fieldMappings;
    private final List<OmittedField> omittedFields;
    private final TablePlacement placement;
    private final String dialectCode;

    private Materialization(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                            TargetKind targetKind, String targetName, List<FieldMapping> fieldMappings,
                            List<OmittedField> omittedFields, TablePlacement placement, String dialectCode) {
        this.id = Objects.requireNonNull(id, "id");
        this.entityCode = Objects.requireNonNull(entityCode, "entityCode");
        this.entityVersion = Objects.requireNonNull(entityVersion, "entityVersion");
        this.applicationCode = Objects.requireNonNull(applicationCode, "applicationCode");
        this.targetKind = Objects.requireNonNull(targetKind, "targetKind");
        this.targetName = Objects.requireNonNull(targetName, "targetName");
        this.fieldMappings = List.copyOf(fieldMappings);
        this.omittedFields = List.copyOf(omittedFields);
        this.placement = placement;
        this.dialectCode = normalizeDialect(dialectCode);
    }

    public static Materialization create(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                                         TargetKind targetKind, String targetName,
                                         List<FieldMapping> fieldMappings, List<OmittedField> omittedFields,
                                         EntityReader entities, MaterializationRepository repository) {
        return create(id, entityCode, entityVersion, applicationCode, targetKind, targetName,
                fieldMappings, omittedFields, null, DEFAULT_DIALECT, entities, repository);
    }

    public static Materialization create(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                                         TargetKind targetKind, String targetName,
                                         List<FieldMapping> fieldMappings, List<OmittedField> omittedFields,
                                         TablePlacement placement,
                                         EntityReader entities, MaterializationRepository repository) {
        return create(id, entityCode, entityVersion, applicationCode, targetKind, targetName,
                fieldMappings, omittedFields, placement, DEFAULT_DIALECT, entities, repository);
    }

    public static Materialization create(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                                         TargetKind targetKind, String targetName,
                                         List<FieldMapping> fieldMappings, List<OmittedField> omittedFields,
                                         TablePlacement placement, String dialectCode,
                                         EntityReader entities, MaterializationRepository repository) {
        if (id == null || entityCode == null || entityVersion == null || applicationCode == null
                || targetKind == null || entities == null || repository == null) {
            throw new ValidationFailedException("Materialization requires an identity, entity, target and ports",
                    "materialization");
        }
        if (targetName == null || targetName.isBlank()) {
            throw new ValidationFailedException("targetName is required", "targetName");
        }
        if (repository.exists(applicationCode, targetKind, targetName)) {
            throw new TargetDuplicateException(applicationCode, targetKind, targetName);
        }
        return validated(id, entityCode, entityVersion, applicationCode, targetKind, targetName,
                fieldMappings, omittedFields, placement, dialectCode, entities);
    }

    /**
     * Upgrades an existing target to a newer version of the same entity, keeping its identity.
     * Target uniqueness is not re-checked here: the caller must have verified the existing target.
     */
    public static Materialization upgrade(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                                          TargetKind targetKind, String targetName,
                                          List<FieldMapping> fieldMappings, List<OmittedField> omittedFields,
                                          EntityReader entities) {
        return upgrade(id, entityCode, entityVersion, applicationCode, targetKind, targetName,
                fieldMappings, omittedFields, null, DEFAULT_DIALECT, entities);
    }

    public static Materialization upgrade(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                                          TargetKind targetKind, String targetName,
                                          List<FieldMapping> fieldMappings, List<OmittedField> omittedFields,
                                          TablePlacement placement, EntityReader entities) {
        return upgrade(id, entityCode, entityVersion, applicationCode, targetKind, targetName,
                fieldMappings, omittedFields, placement, DEFAULT_DIALECT, entities);
    }

    public static Materialization upgrade(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                                          TargetKind targetKind, String targetName,
                                          List<FieldMapping> fieldMappings, List<OmittedField> omittedFields,
                                          TablePlacement placement, String dialectCode, EntityReader entities) {
        return validated(id, entityCode, entityVersion, applicationCode, targetKind, targetName,
                fieldMappings, omittedFields, placement, dialectCode, entities);
    }

    private static Materialization validated(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                                             TargetKind targetKind, String targetName,
                                             List<FieldMapping> fieldMappings, List<OmittedField> omittedFields,
                                             TablePlacement placement, String dialectCode, EntityReader entities) {
        if (id == null || entityCode == null || entityVersion == null || applicationCode == null
                || targetKind == null || entities == null) {
            throw new ValidationFailedException("Materialization requires an identity, entity, target and ports",
                    "materialization");
        }
        if (targetName == null || targetName.isBlank()) {
            throw new ValidationFailedException("targetName is required", "targetName");
        }
        LogicalEntity entity = entities.read(entityCode, entityVersion)
                .orElseThrow(() -> new NotFoundException(
                        "Entity version not found: " + entityCode.value() + "@" + entityVersion));
        if (!entity.code().equals(entityCode) || !entity.version().equals(entityVersion)) {
            throw new NotFoundException("Entity version not found: " + entityCode.value() + "@" + entityVersion);
        }
        if (entity.status() == cn.org.openbanking.dcc.domain.shared.LifecycleStatus.DEPRECATED) {
            throw new ValidationFailedException("Entity version must be published: "
                    + entityCode.value() + "@" + entityVersion, "entityVersion");
        }

        Map<String, LogicalField> available = new HashMap<>();
        for (LogicalField field : entity.fields()) {
            available.put(field.code().value(), field);
        }
        List<FieldMapping> mappings = fieldMappings == null ? List.of() : List.copyOf(fieldMappings);
        List<OmittedField> omissions = omittedFields == null ? List.of() : List.copyOf(omittedFields);

        Set<String> mappedCodes = new HashSet<>();
        Set<String> mappedTargets = new HashSet<>();
        for (FieldMapping mapping : mappings) {
            LogicalField field = requireField(available, mapping.fieldCode());
            if (!mappedCodes.add(field.code().value())) {
                throw new DuplicateCodeException("Field mapped more than once: " + field.code().value());
            }
            if (!mappedTargets.add(mapping.targetField())) {
                throw new DuplicateCodeException("Target field mapped more than once: " + mapping.targetField());
            }
            mapping.validateAgainst(field);
        }

        Set<String> omittedCodes = new HashSet<>();
        for (OmittedField omission : omissions) {
            LogicalField field = requireField(available, omission.fieldCode());
            if (!omittedCodes.add(field.code().value())) {
                throw new DuplicateCodeException("Field omitted more than once: " + field.code().value());
            }
            if (mappedCodes.contains(field.code().value())) {
                throw new ValidationFailedException("Field is both mapped and omitted: " + field.code().value(),
                        "omittedFields");
            }
        }

        for (LogicalField field : entity.fields()) {
            String code = field.code().value();
            if (field.identity() && !mappedCodes.contains(code)) {
                throw new RequiredFieldUnmappedException("Identity field must be mapped: " + code, code);
            }
            if (field.required() && !mappedCodes.contains(code) && !omittedCodes.contains(code)) {
                throw new RequiredFieldUnmappedException("Required field is neither mapped nor omitted: " + code, code);
            }
        }
        return new Materialization(id, entityCode, entityVersion, applicationCode, targetKind, targetName,
                mappings, omissions, validatedPlacement(placement, available, mappedCodes), dialectCode);
    }

    private static TablePlacement validatedPlacement(TablePlacement placement, Map<String, LogicalField> available,
                                                     Set<String> mappedCodes) {
        if (placement == null) {
            return null;
        }
        requirePlacementKey(placement.sharding() == null ? null : placement.sharding().keyField(),
                available, mappedCodes, "placement.sharding.keyField");
        requirePlacementKey(placement.partitioning() == null ? null : placement.partitioning().keyField(),
                available, mappedCodes, "placement.partitioning.keyField");
        return placement;
    }

    private static void requirePlacementKey(Code fieldCode, Map<String, LogicalField> available,
                                            Set<String> mappedCodes, String path) {
        if (fieldCode == null) {
            return;
        }
        if (!available.containsKey(fieldCode.value()) || !mappedCodes.contains(fieldCode.value())) {
            throw new ValidationFailedException("Placement key field is not mapped: " + fieldCode.value(), path);
        }
    }

    /** Reconstitutes a stored projection without re-running target uniqueness or publication checks. */
    public static Materialization restore(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                                          TargetKind targetKind, String targetName,
                                          List<FieldMapping> fieldMappings, List<OmittedField> omittedFields) {
        return restore(id, entityCode, entityVersion, applicationCode, targetKind, targetName,
                fieldMappings, omittedFields, null, DEFAULT_DIALECT);
    }

    public static Materialization restore(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                                          TargetKind targetKind, String targetName,
                                          List<FieldMapping> fieldMappings, List<OmittedField> omittedFields,
                                          TablePlacement placement) {
        return restore(id, entityCode, entityVersion, applicationCode, targetKind, targetName,
                fieldMappings, omittedFields, placement, DEFAULT_DIALECT);
    }

    public static Materialization restore(UUID id, Code entityCode, SemVer entityVersion, Code applicationCode,
                                          TargetKind targetKind, String targetName,
                                          List<FieldMapping> fieldMappings, List<OmittedField> omittedFields,
                                          TablePlacement placement, String dialectCode) {
        if (id == null || entityCode == null || entityVersion == null || applicationCode == null
                || targetKind == null || targetName == null || targetName.isBlank()) {
            throw new ValidationFailedException("Materialization snapshot is incomplete", "materialization");
        }
        return new Materialization(id, entityCode, entityVersion, applicationCode, targetKind, targetName,
                fieldMappings == null ? List.of() : fieldMappings,
                omittedFields == null ? List.of() : omittedFields, placement, dialectCode);
    }

    public UUID id() {
        return id;
    }

    public Code entityCode() {
        return entityCode;
    }

    public SemVer entityVersion() {
        return entityVersion;
    }

    public Code applicationCode() {
        return applicationCode;
    }

    public TargetKind targetKind() {
        return targetKind;
    }

    public String targetName() {
        return targetName;
    }

    public List<FieldMapping> fieldMappings() {
        return fieldMappings;
    }

    public List<OmittedField> omittedFields() {
        return omittedFields;
    }

    public TablePlacement placement() {
        return placement;
    }

    public String dialectCode() {
        return dialectCode;
    }

    private static String normalizeDialect(String code) {
        return code == null || code.isBlank() ? DEFAULT_DIALECT : code.trim().toUpperCase(Locale.ROOT);
    }

    public boolean maps(Code fieldCode) {
        return fieldMappings.stream().anyMatch(mapping -> mapping.fieldCode().equals(fieldCode));
    }

    public boolean omits(Code fieldCode) {
        return omittedFields.stream().anyMatch(omission -> omission.fieldCode().equals(fieldCode));
    }

    private static LogicalField requireField(Map<String, LogicalField> available, Code fieldCode) {
        LogicalField field = available.get(fieldCode.value());
        if (field == null) {
            throw new NotFoundException("Field not found in entity: " + fieldCode.value());
        }
        return field;
    }
}
