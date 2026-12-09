package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable generation context: one frozen L2 version, one L3 projection and every dictionary
 * item that its fields reference. All derived views are computed in input order.
 */
public record GenerationInput(LogicalEntity entity, Materialization materialization,
                              Map<Code, DictionaryItem> dictionaries) {

    private static final JavaTypeStrategy DEFAULT_JAVA_TYPES = new DefaultJavaTypeStrategy();
    private static final OpenApiTypeStrategy DEFAULT_OPEN_API_TYPES = new DefaultOpenApiTypeStrategy();

    public GenerationInput {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(materialization, "materialization");
        Objects.requireNonNull(dictionaries, "dictionaries");
        dictionaries = Map.copyOf(dictionaries);
        if (!entity.code().equals(materialization.entityCode())
                || !entity.version().equals(materialization.entityVersion())) {
            throw new IllegalArgumentException("Materialization does not target this entity version: "
                    + entity.code().value() + "@" + entity.version());
        }
    }

    public GenerationInput(LogicalEntity entity, Materialization materialization, List<DictionaryItem> items) {
        this(entity, materialization, index(items));
    }

    public static GenerationInput of(LogicalEntity entity, Materialization materialization,
                                     DictionaryItem... items) {
        return new GenerationInput(entity, materialization, List.of(items));
    }

    public Optional<DictionaryItem> dictionary(Code code) {
        return Optional.ofNullable(dictionaries.get(code));
    }

    public Optional<DictionaryItem> dictionary(String code) {
        return dictionaries.entrySet().stream()
                .filter(entry -> entry.getKey().value().equals(code))
                .map(Map.Entry::getValue)
                .findFirst();
    }

    /** MCP-style model reference, derived from the L2 content hash. */
    public String modelRef() {
        return entity.code().value() + "@sha256:" + entity.contentHash();
    }

    /** Header payload used by every generated carrier. */
    public String modelHeader() {
        return "model@sha256:" + entity.contentHash();
    }

    /** Entity-version anchor paired with {@link #modelHeader()}: {@code customer@1.2.0}. */
    public String entityRef() {
        return entity.code().value() + "@" + entity.version();
    }

    /** Mapped fields in entity declaration order, with target-side widening applied. */
    public List<ArtifactField> fields() {
        return fields(DEFAULT_JAVA_TYPES, DEFAULT_OPEN_API_TYPES);
    }

    /** Same fields with target-language types resolved through injectable strategies. */
    public List<ArtifactField> fields(JavaTypeStrategy javaTypes, OpenApiTypeStrategy openApiTypes) {
        Objects.requireNonNull(javaTypes, "javaTypes");
        Objects.requireNonNull(openApiTypes, "openApiTypes");
        Map<String, FieldMapping> byFieldCode = new LinkedHashMap<>();
        for (FieldMapping mapping : materialization.fieldMappings()) {
            byFieldCode.put(mapping.fieldCode().value(), mapping);
        }

        List<ArtifactField> resolved = new ArrayList<>();
        for (LogicalField field : entity.fields()) {
            FieldMapping mapping = byFieldCode.get(field.code().value());
            if (mapping == null) {
                continue;
            }
            DictionaryItem dictionary = field.dictionaryCode() == null
                    ? null : dictionaries.get(field.dictionaryCode());
            DataType type = dictionary == null ? field.inlineType() : dictionary.dataType();
            if (type == null) {
                throw new IllegalArgumentException("No data type for field: " + field.code().value());
            }
            Integer length = widen(field.length() == null && dictionary != null ? dictionary.length() : field.length(),
                    mapping.length());
            Integer precision = widen(field.precision() == null && dictionary != null
                    ? dictionary.precision() : field.precision(), mapping.precision());
            Integer scale = widen(field.scale() == null && dictionary != null ? dictionary.scale() : field.scale(),
                    mapping.scale());
            resolved.add(new ArtifactField(field.code().value(), mapping.targetField(), type, length, precision,
                    scale, field.required(), mapping.allowsNull(field), field.identity(),
                    dictionary == null ? null : dictionary.pattern(),
                    dictionary == null ? List.of() : dictionary.enumValues(),
                    TypeMapping.sql(type, length, precision, scale), javaTypes.type(type),
                    openApiTypes.type(type), openApiTypes.format(type)));
        }
        return List.copyOf(resolved);
    }

    private static Integer widen(Integer upstream, Integer target) {
        if (target == null) {
            return upstream;
        }
        return upstream == null ? target : Math.max(upstream, target);
    }

    private static Map<Code, DictionaryItem> index(List<DictionaryItem> items) {
        if (items == null) {
            return Map.of();
        }
        Map<Code, DictionaryItem> indexed = new LinkedHashMap<>();
        for (DictionaryItem item : items) {
            indexed.put(item.code(), item);
        }
        return indexed;
    }
}
