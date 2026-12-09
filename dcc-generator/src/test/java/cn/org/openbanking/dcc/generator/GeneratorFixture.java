package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.EnumValue;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.DictionaryConstraint;
import cn.org.openbanking.dcc.domain.model.EntityView;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.model.ModelReferences;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.generator.dialect.PostgreSqlDialect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Shared v2 fixtures: customer 1.2.0, fixed UUIDs, no clocks and no IO. */
final class GeneratorFixture {

    static final Code ENTITY = new Code("customer");
    static final Code APPLICATION = new Code("crm");
    static final Code ID_DICTIONARY = new Code("basic.uuid");
    static final Code MOBILE_DICTIONARY = new Code("phone.mobile");
    static final Code AMOUNT_DICTIONARY = new Code("money.amount");
    static final Code LABEL_DICTIONARY = new Code("contact.label");
    static final Code ID_FIELD = new Code("customer.id");
    static final Code MOBILE_FIELD = new Code("customer.mobile");
    static final Code AMOUNT_FIELD = new Code("customer.amount");
    static final Code LABEL_FIELD = new Code("customer.label");

    /** Contains a quote, backslash and raw markup characters: JSON-escaped, never HTML-escaped. */
    static final String LABEL_PATTERN = "^[\"<&]+$";

    final Map<Code, DictionaryItem> dictionaries = new LinkedHashMap<>();
    final LogicalEntity entity;

    GeneratorFixture() {
        dictionary(ID_DICTIONARY, "标识", DataType.UUID, null, null, null, true, null, Sensitivity.INTERNAL);
        dictionary(MOBILE_DICTIONARY, "手机号", DataType.STRING, 32, null, null, true, "^1[0-9]{10}$",
                Sensitivity.CONFIDENTIAL);
        dictionary(AMOUNT_DICTIONARY, "金额", DataType.DECIMAL, null, 18, 2, false, null, Sensitivity.INTERNAL);
        dictionary(LABEL_DICTIONARY, "标签", DataType.STRING, 16, null, null, false, LABEL_PATTERN,
                Sensitivity.PUBLIC);

        ModelReferences references = new ModelReferences() {
            @Override
            public Optional<LifecycleStatus> conceptStatus(Code code) {
                return Optional.of(LifecycleStatus.ACTIVE);
            }

            @Override
            public Optional<DictionaryConstraint> dictionary(Code code) {
                DictionaryItem item = dictionaries.get(code);
                if (item == null) {
                    return Optional.empty();
                }
                return Optional.of(new DictionaryConstraint(code, item.dataType(), item.required(), item.length(),
                        item.precision(), item.scale(), item.sensitivity(), item.status()));
            }

            @Override
            public Optional<EntityView> entity(Code code) {
                return Optional.empty();
            }
        };

        LogicalField id = LogicalField.dictionary(ID_FIELD, "标识", ID_DICTIONARY, true, null, null, null, true,
                Sensitivity.INTERNAL, null, references);
        LogicalField mobile = LogicalField.dictionary(MOBILE_FIELD, "手机号", MOBILE_DICTIONARY, true, 32, null,
                null, false, Sensitivity.CONFIDENTIAL, null, references);
        LogicalField amount = LogicalField.dictionary(AMOUNT_FIELD, "金额", AMOUNT_DICTIONARY, false, null, 18, 2,
                false, Sensitivity.INTERNAL, null, references);
        LogicalField label = LogicalField.dictionary(LABEL_FIELD, "标签", LABEL_DICTIONARY, false, 16, null, null,
                false, Sensitivity.PUBLIC, null, references);
        entity = LogicalEntity.create(UUID.fromString("00000000-0000-0000-0000-000000000001"), ENTITY, "客户实体",
                ENTITY, null, SemVer.parse("1.2.0"), null, List.of(id, mobile, amount, label), references).publish();
    }

    /** Test-local default dialect; production gets it from the DialectRegistry bean. */
    static ArtifactGenerator generator() {
        TemplateRenderer templates = new TemplateRenderer();
        DdlFormatHandler ddl = new DdlFormatHandler(templates);
        List<ArtifactFormatHandler> handlers = new ArrayList<>(handlers(templates));
        handlers.removeIf(handler -> handler.format() == Format.DDL);
        handlers.add(ddl);
        return new ArtifactGenerator(new ArtifactFormatRegistry(handlers),
                new DialectRegistry(List.of(new PostgreSqlDialect())), List.of(ddl));
    }

    static List<ArtifactFormatHandler> handlers(TemplateRenderer templates) {
        return handlers(templates, new DefaultJavaTypeStrategy(), new DefaultOpenApiTypeStrategy());
    }

    static List<ArtifactFormatHandler> handlers(TemplateRenderer templates, JavaTypeStrategy javaTypes,
                                                OpenApiTypeStrategy openApiTypes) {
        return List.of(new DdlFormatHandler(templates), new OpenApiFormatHandler(templates, javaTypes, openApiTypes),
                new DtoFormatHandler(templates, javaTypes, openApiTypes),
                new ValidationFormatHandler(templates, javaTypes, openApiTypes));
    }

    GenerationInput input(String targetName) {
        return new GenerationInput(entity, materialization(targetName), dictionaries);
    }

    static Materialization materialization(String targetName) {
        // Mapping order deliberately differs from the entity field order.
        List<FieldMapping> mappings = List.of(
                FieldMapping.of(LABEL_FIELD, "label", null, null, null, Masking.NONE, null),
                FieldMapping.of(AMOUNT_FIELD, "total_amount", null, null, null, Masking.NONE, null),
                FieldMapping.of(MOBILE_FIELD, "mobile", 32, null, null, Masking.PARTIAL, false),
                FieldMapping.of(ID_FIELD, "id", null, null, null, Masking.NONE, false));
        return Materialization.restore(UUID.fromString("00000000-0000-0000-0000-000000000002"), ENTITY,
                SemVer.parse("1.2.0"), APPLICATION, TargetKind.TABLE, targetName, mappings, List.of());
    }

    private void dictionary(Code code, String name, DataType type, Integer length, Integer precision, Integer scale,
                            boolean required, String pattern, Sensitivity sensitivity) {
        List<EnumValue> values = type == DataType.ENUM ? List.of(new EnumValue("A", "A")) : List.of();
        DictionaryItem item = DictionaryItem.restore(UUID.nameUUIDFromBytes(code.value().getBytes()), code, name,
                type, length, precision, scale, required, pattern, values, sensitivity, LifecycleStatus.ACTIVE);
        dictionaries.put(code, item);
    }
}
