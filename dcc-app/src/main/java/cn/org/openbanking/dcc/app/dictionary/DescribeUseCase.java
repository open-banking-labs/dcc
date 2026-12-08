package cn.org.openbanking.dcc.app.dictionary;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.EnumValue;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads L1/L2 definitions and inlines referenced dictionary items into entity fields. */
public class DescribeUseCase {

    public record Command(MetadataKind kind, String code, String version) {
    }

    public record DictionaryRef(String code, String dataType, boolean required, Integer length, Integer precision,
                                Integer scale, String pattern, List<EnumValue> enumValues, String sensitivity,
                                String status) {
    }

    public record FieldView(String code, String name, String dictionaryCode, String dataType, boolean required,
                            Integer length, Integer precision, Integer scale, String sensitivity, boolean identity,
                            String derivedExpression, DictionaryRef dictionary) {
    }

    public record Result(MetadataKind kind, String code, String name, String status, String version,
                         String description, List<String> aliases, String domainCode, String owner,
                         String sensitivity, List<FieldView> fields, List<DictionaryRef> references) {

        /** Old result shape without concept governance fields. */
        public Result(MetadataKind kind, String code, String name, String status, String version,
                      String description, List<String> aliases, List<FieldView> fields,
                      List<DictionaryRef> references) {
            this(kind, code, name, status, version, description, aliases, null, null, null, fields, references);
        }
    }

    private final ConceptRepository concepts;
    private final DictionaryRepository dictionaries;
    private final EntityRepository entities;

    public DescribeUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities) {
        this.concepts = concepts;
        this.dictionaries = dictionaries;
        this.entities = entities;
    }

    @Transactional(readOnly = true)
    public Result execute(Command command) {
        if (command.kind() == null) {
            throw new ValidationFailedException("kind is required", "kind");
        }
        if (command.code() == null || command.code().isBlank()) {
            throw new ValidationFailedException("code is required", "code");
        }
        Code code = new Code(command.code());
        return switch (command.kind()) {
            case CONCEPT -> concept(code);
            case DICTIONARY -> dictionary(code);
            case ENTITY -> entity(code, command.version());
        };
    }

    private Result concept(Code code) {
        Concept concept = concepts.findByCode(code)
                .orElseThrow(() -> new NotFoundException("Concept not found: " + code.value()));
        return new Result(MetadataKind.CONCEPT, concept.code().value(), concept.name(), concept.status().name(),
                null, concept.definition(), concept.aliases(), concept.domainCode(), concept.owner(),
                concept.sensitivity().name(), List.of(), List.of());
    }

    private Result dictionary(Code code) {
        DictionaryItem item = dictionaries.findByCode(code)
                .orElseThrow(() -> new NotFoundException("Dictionary not found: " + code.value()));
        DictionaryRef ref = ref(item);
        return new Result(MetadataKind.DICTIONARY, item.code().value(), item.name(), item.status().name(), null,
                item.pattern(), List.of(), null, null, null, List.of(), List.of(ref));
    }

    private Result entity(Code code, String version) {
        LogicalEntity entity = (version == null || version.isBlank()
                ? entities.findCurrent(code)
                : entities.find(code, SemVer.parse(version)))
                .orElseThrow(() -> new NotFoundException("Entity not found: " + code.value()));

        Map<String, DictionaryRef> refs = new LinkedHashMap<>();
        List<FieldView> fields = new ArrayList<>();
        for (LogicalField field : entity.fields()) {
            DictionaryRef ref = null;
            if (field.dictionaryCode() != null) {
                DictionaryItem item = dictionaries.findByCode(field.dictionaryCode())
                        .orElseThrow(() -> new NotFoundException(
                                "Dictionary item not found: " + field.dictionaryCode().value()));
                ref = ref(item);
                refs.putIfAbsent(item.code().value(), ref);
            }
            fields.add(new FieldView(field.code().value(), field.name(),
                    field.dictionaryCode() == null ? null : field.dictionaryCode().value(),
                    ref != null ? ref.dataType() : field.inlineType().name(), field.required(), field.length(),
                    field.precision(), field.scale(), field.sensitivity().name(), field.identity(),
                    field.derivedExpression(), ref));
        }
        return new Result(MetadataKind.ENTITY, entity.code().value(), entity.name(), entity.status().name(),
                entity.version().toString(), entity.description(), List.of(), null, null, null,
                List.copyOf(fields), List.copyOf(refs.values()));
    }

    private static DictionaryRef ref(DictionaryItem item) {
        return new DictionaryRef(item.code().value(), item.dataType().name(), item.required(), item.length(),
                item.precision(), item.scale(), item.pattern(), item.enumValues(), item.sensitivity().name(),
                item.status().name());
    }
}
