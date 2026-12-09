package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.ApplyMode;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.TargetFormat;
import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.drift.DriftUseCase;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.export.ExportUseCase;
import cn.org.openbanking.dcc.app.generate.GenerateUseCase;
import cn.org.openbanking.dcc.app.impact.ImpactUseCase;
import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import cn.org.openbanking.dcc.client.ApplyRequest;
import cn.org.openbanking.dcc.client.ApplyResponse;
import cn.org.openbanking.dcc.client.DescribeResponse;
import cn.org.openbanking.dcc.client.DriftRequest;
import cn.org.openbanking.dcc.client.DriftResponse;
import cn.org.openbanking.dcc.client.FieldMappingRequest;
import cn.org.openbanking.dcc.client.GenerateRequest;
import cn.org.openbanking.dcc.client.GenerateResponse;
import cn.org.openbanking.dcc.client.ImpactResponse;
import cn.org.openbanking.dcc.client.MapRequest;
import cn.org.openbanking.dcc.client.MapResponse;
import cn.org.openbanking.dcc.client.SearchResponse;
import cn.org.openbanking.dcc.client.ValidateResponse;
import cn.org.openbanking.dcc.domain.export.ExportJob;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pure MCP protocol mapping: arguments ⇄ commands ⇄ structured results. */
@Component
public final class McpProtocolMapper {

    private static final TypeReference<Map<String, Object>> PAYLOAD = new TypeReference<>() {
    };

    private final JsonMapper mapper;

    public McpProtocolMapper(JsonMapper mapper) {
        this.mapper = mapper;
    }

    public Map<String, Object> payload(Object value) {
        return value == null ? Map.of() : mapper.convertValue(value, PAYLOAD);
    }

    public MetadataKind kind(String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException("kind is required", "kind");
        }
        return parse(MetadataKind.class, value, "kind");
    }

    public ApplyUseCase.Command applyCommand(String kind, Object payload, String mode, String message) {
        ApplyMode applyMode = mode == null || mode.isBlank()
                ? ApplyMode.CREATE : parse(ApplyMode.class, mode, "mode");
        return new ApplyUseCase.Command(kind(kind), payload(payload), applyMode, message);
    }

    public ValidateUseCase.Command validateCommand(String kind, Object payload, String baseVersion) {
        return new ValidateUseCase.Command(kind(kind), payload(payload), baseVersion);
    }

    public MapUseCase.Command mapCommand(String entityCode, String entityVersion, String applicationCode,
                                         String targetKind, String targetName, List<FieldMappingRequest> mappings,
                                         List<cn.org.openbanking.dcc.client.OmittedFieldRequest> omissions) {
        return mapCommand(entityCode, entityVersion, applicationCode, targetKind, targetName, mappings, omissions,
                null);
    }

    public MapUseCase.Command mapCommand(String entityCode, String entityVersion, String applicationCode,
                                         String targetKind, String targetName, List<FieldMappingRequest> mappings,
                                         List<cn.org.openbanking.dcc.client.OmittedFieldRequest> omissions,
                                         String dialectCode) {
        List<MapUseCase.MappingCommand> mapped = mappings == null ? List.of()
                : mappings.stream().map(this::mapping).toList();
        List<MapUseCase.OmittedCommand> omitted = omissions == null ? List.of()
                : omissions.stream()
                        .map(item -> new MapUseCase.OmittedCommand(item.fieldCode(), item.reason()))
                        .toList();
        return new MapUseCase.Command(entityCode, entityVersion, applicationCode,
                parse(TargetKind.class, targetKind, "targetKind"), targetName, mapped, omitted, dialectCode);
    }

    public GenerateUseCase.Command generateCommand(String entityCode, String entityVersion, String applicationCode,
                                                   String targetKind, String targetName, String format) {
        return new GenerateUseCase.Command(entityCode, entityVersion, applicationCode, targetKind, targetName, format);
    }

    public ImpactUseCase.Command impactCommand(String kind, String code, String change) {
        return new ImpactUseCase.Command(kind(kind), code, change);
    }

    public DriftUseCase.Command driftCommand(DriftRequest request) {
        return new DriftUseCase.Command(request.applicationCode());
    }

    public ExportUseCase.Command exportCommand(String type, String format, String templateCode,
                                               String applicationCode, List<String> codes, String dialect,
                                               Boolean baseline) {
        return new ExportUseCase.Command(type, format, templateCode, applicationCode, codes, dialect, baseline);
    }

    public Map<String, Object> exportJob(ExportJob job) {
        return Map.of("id", job.id().toString(), "status", job.status().name());
    }

    public Map<String, Object> exportStatus(ExportJob job) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", job.id().toString());
        result.put("status", job.status().name());
        result.put("fileName", job.fileName());
        return result;
    }

    public SearchResponse search(cn.org.openbanking.dcc.app.search.SearchUseCase.Result result) {
        return new SearchResponse(result.results().stream()
                .map(hit -> new SearchResponse.SearchHit(hit.kind(), hit.code(), hit.name(), hit.summary(),
                        hit.status(), hit.usageCount(), hit.score()))
                .toList());
    }

    public DescribeResponse describe(DescribeUseCase.Result result) {
        return new DescribeResponse(result.kind().name(), result.code(), result.name(), result.status(),
                result.version(), result.description(), result.aliases(), result.domainCode(), result.owner(),
                result.sensitivity(), result.fields().stream().map(this::field).toList(),
                result.references().stream().map(this::dictionary).toList());
    }

    public ValidateResponse validate(ValidateUseCase.Result result) {
        return new ValidateResponse(result.valid(),
                result.changeKind() == null ? null : result.changeKind().name(),
                result.violations().stream()
                        .map(item -> new ValidateResponse.Violation(item.code(), item.path(), item.message(),
                                item.fix()))
                        .toList(),
                result.warnings());
    }

    public ApplyResponse apply(ApplyUseCase.Result result) {
        return new ApplyResponse(result.code(), result.version(), result.status(),
                result.changeKind() == null ? null : result.changeKind().name(), result.changeRequestId());
    }

    public MapResponse map(MapUseCase.Result result) {
        return new MapResponse(result.materializationId(), result.artifacts().stream()
                .map(item -> new MapResponse.Artifact(item.kind(), item.ref(), item.contentHash()))
                .toList());
    }

    public GenerateResponse generate(GenerateUseCase.Result result) {
        return new GenerateResponse(result.modelRef(), result.files().stream()
                .map(file -> new GenerateResponse.GeneratedFileResponse(file.name(), file.mediaType(), file.content(),
                        file.sha256()))
                .toList());
    }

    public ImpactResponse impact(ImpactUseCase.Result result) {
        return new ImpactResponse(result.total(), result.impacts().stream()
                .map(item -> new ImpactResponse.Impact(item.kind(), item.code(), item.field(), item.reason(),
                        item.severity()))
                .toList());
    }

    public DriftResponse drift(DriftUseCase.Result result) {
        return new DriftResponse(result.findings().stream()
                .map(item -> new DriftResponse.Finding(item.kind(), item.ref(), item.severity(),
                        item.expected(), item.actual()))
                .toList());
    }

    private DescribeResponse.FieldView field(DescribeUseCase.FieldView field) {
        return new DescribeResponse.FieldView(field.code(), field.name(), field.dictionaryCode(), field.dataType(),
                field.required(), field.length(), field.precision(), field.scale(), field.sensitivity(),
                field.identity(), field.derivedExpression(),
                field.dictionary() == null ? null : dictionary(field.dictionary()));
    }

    private DescribeResponse.DictionaryRef dictionary(DescribeUseCase.DictionaryRef ref) {
        return new DescribeResponse.DictionaryRef(ref.code(), ref.dataType(), ref.required(), ref.length(),
                ref.precision(), ref.scale(), ref.pattern(),
                ref.enumValues().stream()
                        .map(value -> new DescribeResponse.EnumValue(value.code(), value.label()))
                        .toList(),
                ref.sensitivity(), ref.status());
    }

    private MapUseCase.MappingCommand mapping(FieldMappingRequest request) {
        return new MapUseCase.MappingCommand(request.fieldCode(), request.targetField(), request.length(),
                request.precision(), request.scale(),
                request.masking() == null ? null : parse(Masking.class, request.masking(), "masking"),
                request.nullable());
    }

    private static <T extends Enum<T>> T parse(Class<T> type, String value, String path) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new ValidationFailedException(path + " is invalid: " + value, path);
        }
    }
}
