package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.ApplyMode;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.artifact.ArtifactUseCase;
import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.drift.DatabaseDriftUseCase;
import cn.org.openbanking.dcc.app.drift.DriftUseCase;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.export.ExportUseCase;
import cn.org.openbanking.dcc.app.generate.GenerateUseCase;
import cn.org.openbanking.dcc.app.impact.ImpactUseCase;
import cn.org.openbanking.dcc.app.list.ListUseCase;
import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import cn.org.openbanking.dcc.client.ApplyRequest;
import cn.org.openbanking.dcc.client.ApplyResponse;
import cn.org.openbanking.dcc.client.ArtifactResponse;
import cn.org.openbanking.dcc.client.DescribeResponse;
import cn.org.openbanking.dcc.client.DdlScriptResponse;
import cn.org.openbanking.dcc.client.DriftRequest;
import cn.org.openbanking.dcc.client.DriftResponse;
import cn.org.openbanking.dcc.client.DatabaseDriftRequest;
import cn.org.openbanking.dcc.client.DatabaseDriftResponse;
import cn.org.openbanking.dcc.client.FieldMappingRequest;
import cn.org.openbanking.dcc.client.ExportCatalogResponse;
import cn.org.openbanking.dcc.client.ExportCreateRequest;
import cn.org.openbanking.dcc.client.ExportJobResponse;
import cn.org.openbanking.dcc.client.GenerateRequest;
import cn.org.openbanking.dcc.client.GenerateResponse;
import cn.org.openbanking.dcc.client.ImpactResponse;
import cn.org.openbanking.dcc.client.ListResponse;
import cn.org.openbanking.dcc.client.MapRequest;
import cn.org.openbanking.dcc.client.MapResponse;
import cn.org.openbanking.dcc.client.PartitioningRequest;
import cn.org.openbanking.dcc.client.PlacementRequest;
import cn.org.openbanking.dcc.client.SearchResponse;
import cn.org.openbanking.dcc.client.ShardingRequest;
import cn.org.openbanking.dcc.client.ValidateResponse;
import cn.org.openbanking.dcc.domain.ddl.DdlScript;
import cn.org.openbanking.dcc.domain.export.ExportJob;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.PartitionType;
import cn.org.openbanking.dcc.domain.materialize.Partitioning;
import cn.org.openbanking.dcc.domain.materialize.Sharding;
import cn.org.openbanking.dcc.domain.materialize.TablePlacement;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pure protocol mapping: DTO ⇄ command ⇄ DTO. No domain decisions live here. */
@Component
public final class ProtocolMapper {

    private static final TypeReference<Map<String, Object>> PAYLOAD = new TypeReference<>() {
    };

    private final JsonMapper mapper;

    public ProtocolMapper(JsonMapper mapper) {
        this.mapper = mapper;
    }

    public Map<String, Object> payload(Object request) {
        return mapper.convertValue(request, PAYLOAD);
    }

    public MetadataKind kind(String value, MetadataKind fallback) {
        if (value == null || value.isBlank()) {
            if (fallback != null) {
                return fallback;
            }
            throw new ValidationFailedException("kind is required", "kind");
        }
        return parse(MetadataKind.class, value, "kind");
    }

    public ApplyUseCase.Command applyCommand(ApplyRequest request) {
        return new ApplyUseCase.Command(kind(request.kind(), null), payload(request.payload()),
                mode(request.mode()), request.message());
    }

    public ValidateUseCase.Command validateCommand(String kind, Object payload, String baseVersion) {
        return new ValidateUseCase.Command(kind(kind, MetadataKind.ENTITY), payload(payload), baseVersion);
    }

    public MapUseCase.Command mapCommand(MapRequest request) {
        List<MapUseCase.MappingCommand> mappings = request.fieldMappings() == null ? List.of()
                : request.fieldMappings().stream().map(this::mapping).toList();
        List<MapUseCase.OmittedCommand> omissions = request.omittedFields() == null ? List.of()
                : request.omittedFields().stream()
                        .map(item -> new MapUseCase.OmittedCommand(item.fieldCode(), item.reason())).toList();
        return new MapUseCase.Command(request.entityCode(), request.entityVersion(), request.applicationCode(),
                parse(TargetKind.class, request.targetKind(), "targetKind"), request.targetName(), mappings, omissions,
                request.dialectCode(), placement(request.placement()));
    }

    public GenerateUseCase.Command generateCommand(GenerateRequest request) {
        return new GenerateUseCase.Command(request.entityCode(), request.entityVersion(), request.applicationCode(),
                request.targetKind(), request.targetName(), request.format());
    }

    public ImpactUseCase.Command impactCommand(String kind, String code, String change) {
        return new ImpactUseCase.Command(kind(kind, null), code, change);
    }

    public DriftUseCase.Command driftCommand(DriftRequest request) {
        return new DriftUseCase.Command(request.applicationCode());
    }

    public DatabaseDriftUseCase.Command databaseDriftCommand(DatabaseDriftRequest request) {
        return new DatabaseDriftUseCase.Command(request.applicationCode());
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

    public ListResponse<ListResponse.Entry> list(List<ListUseCase.Entry> entries) {
        List<ListResponse.Entry> rows = entries.stream()
                .map(item -> new ListResponse.Entry(item.kind(), item.code(), item.name(), item.status(),
                        item.version(), item.summary(), item.usageCount()))
                .toList();
        return new ListResponse<>(rows, rows);
    }

    public ListResponse<ListResponse.Version> versions(List<ListUseCase.Version> versions) {
        List<ListResponse.Version> rows = versions.stream()
                .map(item -> new ListResponse.Version(item.code(), item.version(), item.name(), item.status(),
                        item.description()))
                .toList();
        return new ListResponse<>(rows, rows);
    }

    public ListResponse<ListResponse.Materialization> materializations(
            List<ListUseCase.MaterializationView> materializations) {
        List<ListResponse.Materialization> rows = materializations.stream()
                .map(item -> new ListResponse.Materialization(item.id(), item.entityCode(), item.entityVersion(),
                        item.applicationCode(), item.targetKind(), item.targetName(), placement(item.placement())))
                .toList();
        return new ListResponse<>(rows, rows);
    }

    public ListResponse<ArtifactResponse> artifacts(List<ArtifactUseCase.View> views) {
        List<ArtifactResponse> rows = views.stream()
                .map(item -> new ArtifactResponse(item.code(), item.ref(), item.kind(), item.contentHash()))
                .toList();
        return new ListResponse<>(rows, rows);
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

    public ExportUseCase.Command exportCommand(ExportCreateRequest request) {
        return new ExportUseCase.Command(request.type(), request.format(), request.templateCode(),
                request.applicationCode(), request.codes(), request.dialect(), request.baseline());
    }

    public ExportJobResponse exportJob(ExportJob job) {
        return new ExportJobResponse(job.id(), job.type().name(), job.format().name(), job.dialectCode(),
                job.type().templateCode(), job.scope().applicationCode(), job.scope().codes(), job.scope().all(),
                job.status().name(), job.fileName(), job.error(), job.createdAt(), job.baseline());
    }

    public DdlScriptResponse ddlScript(DdlScript script) {
        return new DdlScriptResponse(script.scriptVersion(), script.description(), script.applicationCode(),
                script.targetRef(), script.entityCode(), script.fromVersion(), script.toVersion(),
                script.dialectCode(), script.script(), script.checksum(), script.createdAt());
    }

    public ExportCatalogResponse exportCatalog(ExportUseCase.Catalog catalog) {
        List<ExportCatalogResponse.TypeView> types = catalog.types().stream()
                .map(type -> new ExportCatalogResponse.TypeView(type.type().name(), names(type.formats()),
                        type.dialects().stream().map(ExportUseCase.Catalog.DialectView::code).toList(),
                        type.templateCode(), type.description(), type.baselineSupported()))
                .toList();
        List<ExportCatalogResponse.FormatView> formats = catalog.formats().stream()
                .map(format -> new ExportCatalogResponse.FormatView(format.format().name(), format.extension(),
                        format.mediaType()))
                .toList();
        List<ExportCatalogResponse.TemplateView> templates = catalog.templates().stream()
                .map(template -> new ExportCatalogResponse.TemplateView(template.code(), template.type().name(),
                        names(template.formats())))
                .toList();
        List<ExportCatalogResponse.ApplicationView> applications = catalog.applications().stream()
                .map(application -> new ExportCatalogResponse.ApplicationView(application.code(),
                        application.materializations()))
                .toList();
        var counts = catalog.counts();
        return new ExportCatalogResponse(types, formats, templates, applications,
                new ExportCatalogResponse.Counts(counts.dictionaries(), counts.entities(), counts.apis()));
    }

    private static List<String> names(List<? extends Enum<?>> values) {
        return values.stream().map(Enum::name).toList();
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

    public DatabaseDriftResponse databaseDrift(DatabaseDriftUseCase.Result result) {
        return new DatabaseDriftResponse(result.findings().stream()
                .map(item -> new DatabaseDriftResponse.Finding(item.kind(), item.ref(), item.column(),
                        item.severity(), item.message()))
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

    private static TablePlacement placement(PlacementRequest request) {
        if (request == null) {
            return null;
        }
        ShardingRequest sharding = request.sharding();
        PartitioningRequest partitioning = request.partitioning();
        Sharding shard = sharding == null ? null : new Sharding(count(sharding.databaseCount(),
                "placement.sharding.databaseCount"), count(sharding.tableCountPerDatabase(),
                "placement.sharding.tableCountPerDatabase"), new Code(require(sharding.keyField(),
                "placement.sharding.keyField")), sharding.namePattern());
        Partitioning partition = partitioning == null ? null : new Partitioning(
                new Code(require(partitioning.keyField(), "placement.partitioning.keyField")),
                parse(PartitionType.class, partitioning.type(), "placement.partitioning.type"),
                partitioning.count(), partitioning.interval(), partitioning.values());
        return new TablePlacement(shard, partition);
    }

    private static PlacementRequest placement(TablePlacement placement) {
        if (placement == null) {
            return null;
        }
        Sharding shard = placement.sharding();
        Partitioning partition = placement.partitioning();
        return new PlacementRequest(
                shard == null ? null : new ShardingRequest(shard.databaseCount(), shard.tableCountPerDatabase(),
                        shard.keyField().value(), shard.namePattern()),
                partition == null ? null : new PartitioningRequest(partition.keyField().value(),
                        partition.type().name(), partition.count(), partition.interval(), partition.values()));
    }

    private static int count(Integer value, String path) {
        if (value == null) {
            throw new ValidationFailedException(path + " is required", path);
        }
        return value;
    }

    private static String require(String value, String path) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(path + " is required", path);
        }
        return value.trim();
    }

    private MapUseCase.MappingCommand mapping(FieldMappingRequest request) {
        return new MapUseCase.MappingCommand(request.fieldCode(), request.targetField(), request.length(),
                request.precision(), request.scale(),
                request.masking() == null ? null : parse(Masking.class, request.masking(), "masking"),
                request.nullable());
    }

    private ApplyMode mode(String value) {
        return value == null || value.isBlank() ? ApplyMode.CREATE : parse(ApplyMode.class, value, "mode");
    }

    private static <T extends Enum<T>> T parse(Class<T> type, String value, String path) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new ValidationFailedException(path + " is invalid: " + value, path);
        }
    }
}
