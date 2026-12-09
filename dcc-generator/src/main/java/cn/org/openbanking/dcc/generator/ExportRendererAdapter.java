package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportRenderer;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Built-in export templates: all queries go through domain ports, all rendering stays in generator. */
@Component
public class ExportRendererAdapter implements ExportRenderer {

    private static final Pattern OPERATION = Pattern.compile(
            "(?i)^(GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS)\\s+(/\\S*)$");

    public record ApiView(String applicationCode, String method, String path, String targetName, String modelRef,
                          String modelHash, List<FieldView> fields) {
    }

    public record FieldView(String field, String type, String required, String constraints, String description) {
    }

    public record DictionaryRow(String group, DictionaryItem item, int references) {
    }

    private final MaterializationStore materializations;
    private final EntityRepository entities;
    private final DictionaryRepository dictionaries;
    private final ConceptRepository concepts;
    private final ReferenceCounter references;
    private final DialectRegistry dialects;
    private final ArtifactGenerator generator = new ArtifactGenerator();

    public ExportRendererAdapter(MaterializationStore materializations, EntityRepository entities,
                                 DictionaryRepository dictionaries, ConceptRepository concepts,
                                 ReferenceCounter references, DialectRegistry dialects) {
        this.materializations = materializations;
        this.entities = entities;
        this.dictionaries = dictionaries;
        this.concepts = concepts;
        this.references = references;
        this.dialects = dialects;
    }

    @Override
    public RenderedExport renderApiDoc(ExportScope scope, ExportFormat format) {
        List<ApiView> apis = carriers(scope, TargetKind.API).stream().map(this::apiView).toList();
        String markdown = ExportMarkdown.apiDoc(apis, scope);
        return switch (format) {
            case MARKDOWN -> text("api-doc.md", markdown);
            case HTML -> text("api-doc.html", ExportMarkdown.html(markdown));
            case DOCX -> ExportDocuments.apiDoc(apis, scope);
            default -> throw new ValidationFailedException("Unsupported API_DOC format: " + format, "format");
        };
    }

    @Override
    public RenderedExport renderDictionary(ExportScope scope) {
        return ExportDocuments.dictionary(dictionaryRows(scope));
    }

    @Override
    public RenderedExport renderDdl(ExportScope scope, String dialectCode) {
        SqlDialect dialect = dialects.require(dialectCode);
        StringBuilder sql = new StringBuilder("-- DCC DDL export (" + dialect.code() + ")\n")
                .append("-- 范围：").append(scope.description()).append('\n');
        for (Materialization carrier : carriers(scope, TargetKind.TABLE)) {
            LogicalEntity entity = entity(carrier);
            sql.append("-- model@sha256:").append(entity.code().value()).append('@')
                    .append(entity.contentHash()).append('\n');
            GenerationInput input = new GenerationInput(entity, carrier, dictionaries(entity));
            sql.append(generator.generate(input, Format.DDL, dialect).content()).append('\n');
        }
        return text("ddl.sql", sql.toString());
    }

    private ApiView apiView(Materialization carrier) {
        LogicalEntity entity = entity(carrier);
        GenerationInput input = new GenerationInput(entity, carrier, dictionaries(entity));
        List<FieldView> fields = input.fields().stream()
                .map(field -> new FieldView(field.targetField(), field.openApiType(),
                        field.required() ? "是" : "否", constraints(field), description(entity, field.fieldCode())))
                .toList();
        ApiTarget target = target(carrier.targetName());
        return new ApiView(carrier.applicationCode().value(), target.method(), target.path(), carrier.targetName(),
                entity.code().value() + "@" + entity.version(), entity.contentHash(), fields);
    }

    private List<DictionaryRow> dictionaryRows(ExportScope scope) {
        List<DictionaryItem> items = dictionaries.search("", Integer.MAX_VALUE);
        if (!scope.codes().isEmpty()) {
            items = items.stream().filter(item -> scope.matchesCode(item.code().value())).toList();
        }
        if (scope.applicationCode() != null) {
            Set<String> allowed = dictionaryCodesOf(scope.applicationCode());
            items = items.stream().filter(item -> allowed.contains(item.code().value())).toList();
        }
        return items.stream()
                .map(item -> new DictionaryRow(group(item.code()), item,
                        references.countFrom(ReferenceKind.ENTITY, item.code())))
                .sorted(Comparator.comparing(row -> row.item().code().value()))
                .toList();
    }

    private Set<String> dictionaryCodesOf(String applicationCode) {
        Set<String> codes = new LinkedHashSet<>();
        for (Materialization carrier : materializations.findAll()) {
            if (!carrier.applicationCode().value().equals(applicationCode)) {
                continue;
            }
            entity(carrier).fields().stream()
                    .map(LogicalField::dictionaryCode)
                    .filter(code -> code != null)
                    .forEach(code -> codes.add(code.value()));
        }
        return codes;
    }

    private String group(Code dictionaryCode) {
        return entities.search("", Integer.MAX_VALUE).stream()
                .filter(entity -> entity.fields().stream()
                        .anyMatch(field -> dictionaryCode.equals(field.dictionaryCode())))
                .findFirst()
                .map(entity -> concepts.findByCode(entity.conceptCode())
                        .map(Concept::domainCode)
                        .filter(domain -> domain != null && !domain.isBlank())
                        .orElse(entity.conceptCode().value()))
                .orElse("未分组");
    }

    private List<Materialization> carriers(ExportScope scope, TargetKind kind) {
        return materializations.findAll().stream()
                .filter(carrier -> carrier.targetKind() == kind)
                .filter(carrier -> scope.matchesApplication(carrier.applicationCode().value()))
                .filter(carrier -> scope.codes().isEmpty()
                        || scope.matchesCode(carrier.targetName())
                        || scope.matchesCode(carrier.entityCode().value()))
                .sorted(Comparator.comparing((Materialization carrier) -> carrier.applicationCode().value())
                        .thenComparing(Materialization::targetName))
                .toList();
    }

    private LogicalEntity entity(Materialization carrier) {
        return entities.find(carrier.entityCode(), carrier.entityVersion())
                .orElseThrow(() -> new NotFoundException("Entity version not found: "
                        + carrier.entityCode().value() + "@" + carrier.entityVersion()));
    }

    private List<DictionaryItem> dictionaries(LogicalEntity entity) {
        List<DictionaryItem> items = new ArrayList<>();
        for (LogicalField field : entity.fields()) {
            if (field.dictionaryCode() != null) {
                dictionaries.findByCode(field.dictionaryCode()).ifPresent(items::add);
            }
        }
        return items;
    }

    private static String description(LogicalEntity entity, String fieldCode) {
        return entity.fields().stream()
                .filter(field -> field.code().value().equals(fieldCode))
                .map(field -> field.description() == null ? "" : field.description())
                .findFirst().orElse("");
    }

    private static String constraints(ArtifactField field) {
        List<String> parts = new ArrayList<>();
        if (field.length() != null) {
            parts.add("长度 " + field.length());
        }
        if (field.precision() != null) {
            parts.add("精度 " + field.precision());
        }
        if (field.scale() != null) {
            parts.add("小数 " + field.scale());
        }
        if (field.pattern() != null) {
            parts.add("正则 " + field.pattern());
        }
        if (!field.enumValues().isEmpty()) {
            parts.add("枚举 " + String.join(",", field.enumValues().stream().map(value -> value.code()).toList()));
        }
        return parts.isEmpty() ? "-" : String.join("；", parts);
    }

    private static ApiTarget target(String targetName) {
        Matcher matcher = OPERATION.matcher(targetName == null ? "" : targetName.trim());
        if (matcher.matches()) {
            return new ApiTarget(matcher.group(1).toUpperCase(Locale.ROOT), matcher.group(2));
        }
        return new ApiTarget("POST", "/" + (targetName == null ? "" : targetName.trim()));
    }

    private static RenderedExport text(String fileName, String content) {
        return new RenderedExport(fileName, content.getBytes(StandardCharsets.UTF_8));
    }

    private record ApiTarget(String method, String path) {
    }
}
