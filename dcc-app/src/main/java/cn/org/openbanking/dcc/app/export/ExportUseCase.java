package cn.org.openbanking.dcc.app.export;

import cn.org.openbanking.dcc.app.Enums;
import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.app.platform.UsageRecorder;
import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.ddl.DdlScript;
import cn.org.openbanking.dcc.domain.ddl.DdlScriptStore;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.ExportFileStore;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportJob;
import cn.org.openbanking.dcc.domain.export.ExportJobStore;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.export.ExportStatus;
import cn.org.openbanking.dcc.domain.export.ExportType;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ConflictException;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.RateLimitedException;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;

/** One use case shared by REST and MCP: catalog, async job lifecycle and local file lookup. */
public class ExportUseCase {

    private static final Logger log = LoggerFactory.getLogger(ExportUseCase.class);

    /** Message stored on a job whose submission was rejected because the executor queue is full. */
    public static final String QUEUE_FULL_MESSAGE = "export queue is full";

    public record Command(String type, String format, String templateCode, String applicationCode,
                          List<String> codes, String dialect, Boolean baseline) {

        public Command(String type, String format, String templateCode, String applicationCode,
                       List<String> codes, String dialect) {
            this(type, format, templateCode, applicationCode, codes, dialect, false);
        }
    }

    public record FileRef(Path path, String fileName) {
    }

    public record Catalog(List<TypeView> types, List<FormatView> formats, List<TemplateView> templates,
                          List<ApplicationView> applications, Counts counts) {

        public record TypeView(ExportType type, List<ExportFormat> formats, List<DialectView> dialects,
                               String templateCode, String description, boolean baselineSupported) {

            public TypeView(ExportType type, List<ExportFormat> formats, List<DialectView> dialects,
                            String templateCode) {
                this(type, formats, dialects, templateCode, "", false);
            }

            public TypeView(ExportType type, List<ExportFormat> formats, List<DialectView> dialects,
                            String templateCode, String description) {
                this(type, formats, dialects, templateCode, description, false);
            }
        }

        public record DialectView(String code, String displayName) {
        }

        public record FormatView(ExportFormat format, String extension, String mediaType) {
        }

        public record TemplateView(String code, ExportType type, List<ExportFormat> formats) {
        }

        public record ApplicationView(String code, int materializations) {
        }

        public record Counts(int dictionaries, int entities, int apis) {
        }
    }

    private final ExportJobStore jobs;
    private final ExportHandlerRegistry handlers;
    private final ExportFileStore files;
    private final MaterializationStore materializations;
    private final DictionaryRepository dictionaries;
    private final EntityRepository entities;
    private final ReferenceCounter references;
    private final ConceptRepository concepts;
    private final IdGenerator ids;
    private final TenantProvider tenants;
    private final TaskExecutor executor;
    private final DialectRegistry dialects;
    private final DdlScriptStore ddlScripts;
    private final UsageRecorder usage;

    public ExportUseCase(ExportJobStore jobs, ExportHandlerRegistry handlers, ExportFileStore files,
                         MaterializationStore materializations, DictionaryRepository dictionaries,
                         EntityRepository entities, ReferenceCounter references, ConceptRepository concepts,
                         IdGenerator ids, TenantProvider tenants, TaskExecutor executor, DialectRegistry dialects) {
        this(jobs, handlers, files, materializations, dictionaries, entities, references, concepts,
                ids, tenants, executor, dialects, null);
    }

    public ExportUseCase(ExportJobStore jobs, ExportHandlerRegistry handlers, ExportFileStore files,
                         MaterializationStore materializations, DictionaryRepository dictionaries,
                         EntityRepository entities, ReferenceCounter references, ConceptRepository concepts,
                         IdGenerator ids, TenantProvider tenants, TaskExecutor executor, DialectRegistry dialects,
                         DdlScriptStore ddlScripts) {
        this(jobs, handlers, files, materializations, dictionaries, entities, references, concepts,
                ids, tenants, executor, dialects, ddlScripts, UsageRecorder.none());
    }

    public ExportUseCase(ExportJobStore jobs, ExportHandlerRegistry handlers, ExportFileStore files,
                         MaterializationStore materializations, DictionaryRepository dictionaries,
                         EntityRepository entities, ReferenceCounter references, ConceptRepository concepts,
                         IdGenerator ids, TenantProvider tenants, TaskExecutor executor, DialectRegistry dialects,
                         DdlScriptStore ddlScripts, UsageRecorder usage) {
        this.jobs = jobs;
        this.handlers = handlers;
        this.files = files;
        this.materializations = materializations;
        this.dictionaries = dictionaries;
        this.entities = entities;
        this.references = references;
        this.concepts = concepts;
        this.ids = ids;
        this.tenants = tenants;
        this.executor = executor;
        this.dialects = dialects;
        this.ddlScripts = ddlScripts;
        this.usage = usage;
    }

    @Transactional(readOnly = true)
    public Catalog catalog() {
        return catalog(null);
    }

    @Transactional(readOnly = true)
    public Catalog catalog(String applicationCode) {
        List<Materialization> all = materializations.findAll();
        String app = applicationCode == null || applicationCode.isBlank() ? null : applicationCode.trim();
        List<Materialization> selected = app == null ? all
                : all.stream().filter(row -> row.applicationCode().value().equals(app)).toList();

        List<String> applications = all.stream().map(row -> row.applicationCode().value())
                .distinct().sorted().toList();
        if (app != null) {
            applications = applications.stream().filter(app::equals).toList();
        }
        List<Catalog.ApplicationView> applicationViews = applications.stream()
                .map(code -> new Catalog.ApplicationView(code,
                        (int) all.stream().filter(row -> row.applicationCode().value().equals(code)).count()))
                .toList();

        Set<String> entityCodes = new LinkedHashSet<>();
        Set<String> dictionaryCodes = new LinkedHashSet<>();
        for (Materialization row : selected) {
            entityCodes.add(row.entityCode().value());
            entities.find(row.entityCode(), row.entityVersion()).ifPresent(entity -> {
                for (LogicalField field : entity.fields()) {
                    if (field.dictionaryCode() != null) {
                        dictionaryCodes.add(field.dictionaryCode().value());
                    }
                }
            });
        }
        List<DictionaryItem> items = dictionaries.search("", Integer.MAX_VALUE);
        int dictionaryCount = app == null ? items.size() : (int) items.stream()
                .filter(item -> dictionaryCodes.contains(item.code().value())).count();
        int apiCount = (int) selected.stream().filter(row -> row.targetKind().name().equals("API")).count();

        return new Catalog(
                handlers.types().stream()
                        .map(type -> new Catalog.TypeView(type, handlers.formats(type), dialectViews(type),
                                handlers.templateCode(type), handlers.description(type),
                                handlers.baselineSupported(type)))
                        .toList(),
                handlers.formats().stream()
                        .map(format -> new Catalog.FormatView(format, format.extension(), format.mediaType()))
                        .toList(),
                handlers.types().stream()
                        .map(type -> new Catalog.TemplateView(handlers.templateCode(type), type,
                                handlers.formats(type)))
                        .toList(),
                applicationViews,
                new Catalog.Counts(dictionaryCount, entityCodes.size(), apiCount));
    }

    /**
     * Persists the PENDING job, then hands execution to the background executor. A rejected submission is
     * recorded as FAILED so no job can stay PENDING forever; the caller receives a retryable 429.
     */
    public ExportJob create(Command command) {
        ExportType type = Enums.parse(ExportType.class, command.type(), "type");
        ExportFormat format = Enums.parse(ExportFormat.class, command.format(), "format");
        ExportHandler handler = handlers.require(type, format);
        boolean baseline = Boolean.TRUE.equals(command.baseline());
        if (baseline && type != ExportType.DDL) {
            throw new ValidationFailedException("baseline is only supported for DDL", "baseline");
        }
        String dialectCode = ExportJob.DEFAULT_DIALECT;
        ExportScope scope = ExportScope.of(command.applicationCode(), command.codes());
        if (type == ExportType.DDL) {
            String requested = command.dialect() == null || command.dialect().isBlank()
                    ? ExportJob.DEFAULT_DIALECT : command.dialect();
            dialectCode = dialects.require(requested).code();
            validateDdlDialect(dialectCode, scope);
        }
        if (command.templateCode() != null && !command.templateCode().isBlank()
                && !command.templateCode().equals(handler.type().templateCode())) {
            throw new ValidationFailedException("templateCode is invalid for " + type, "templateCode");
        }
        TenantId tenant = tenants.current();
        ExportJob job = ExportJob.create(ids.next(), tenant, type, format, scope, dialectCode, baseline,
                Instant.now());
        jobs.save(job);
        try {
            executor.execute(() -> execute(job));
        } catch (RejectedExecutionException rejected) {
            log.warn("Export job {} rejected by the executor: {}", job.id(), message(rejected));
            try {
                if (!jobs.failPending(job.id(), QUEUE_FULL_MESSAGE)) {
                    log.warn("Export job {} was no longer PENDING after submission was rejected", job.id());
                }
            } catch (RuntimeException storeError) {
                log.error("Export job {} rejected but could not be marked FAILED: {}", job.id(),
                        message(storeError));
            }
            throw new RateLimitedException(QUEUE_FULL_MESSAGE);
        }
        // The job was persisted and accepted by the executor; a rejected or failed submission is not metered.
        usage.record(UsageRecorder.EXPORT);
        return job;
    }

    @Transactional(readOnly = true)
    public ExportJob get(UUID id) {
        return jobs.findById(id)
                .orElseThrow(() -> new NotFoundException("Export job not found: " + id));
    }

    @Transactional(readOnly = true)
    public List<ExportJob> list() {
        return jobs.findAll().stream()
                .sorted(Comparator.comparing(ExportJob::createdAt).reversed()
                        .thenComparing(ExportJob::id))
                .toList();
    }

    @Transactional(readOnly = true)
    public FileRef file(UUID id) {
        ExportJob job = get(id);
        if (job.status() != ExportStatus.SUCCEEDED || job.fileName() == null) {
            throw new ConflictException("Export job is not downloadable: " + job.status());
        }
        Path path = Path.of(files.resolve(job.fileName()));
        if (!Files.isRegularFile(path)) {
            throw new NotFoundException("Export file is missing: " + job.fileName());
        }
        return new FileRef(path, job.fileName());
    }

    private void execute(ExportJob job) {
        try {
            if (!jobs.start(job.id())) {
                log.info("Export job {} is no longer PENDING; skipping execution", job.id());
                return;
            }
        } catch (RuntimeException error) {
            log.warn("Export job {} failed to start: {}", job.id(), message(error));
            failForRecovery(job.id(), ExportStatus.PENDING, message(error));
            return;
        }
        try {
            ExportHandler handler = handlers.require(job.type(), job.format());
            RenderedExport rendered = handler.render(buildSource(job.scope(), job.type(), job.baseline()),
                    job.dialectCode());
            String fileName = job.id() + "-" + rendered.fileName();
            files.save(fileName, rendered.bytes());
            if (!jobs.succeed(job.id(), fileName)) {
                log.warn("Export job {} left RUNNING before completion; result ignored", job.id());
            }
        } catch (RuntimeException error) {
            log.warn("Export job {} failed: {}", job.id(), message(error));
            try {
                if (!jobs.fail(job.id(), message(error))) {
                    log.warn("Export job {} left RUNNING before failure was recorded; error ignored", job.id());
                }
            } catch (RuntimeException nested) {
                log.warn("Export job {} could not record failure: {}", job.id(), message(nested));
                failForRecovery(job.id(), ExportStatus.RUNNING, message(error));
            }
        }
    }

    /** Re-submits a PENDING job found by startup recovery; the tenant context is supplied by the executor. */
    void resume(ExportJob job) {
        executor.execute(() -> execute(job));
    }

    private void failForRecovery(UUID id, ExportStatus expected, String message) {
        try {
            jobs.failForRecovery(id, expected, message);
        } catch (RuntimeException recoveryError) {
            log.warn("Export job {} could not be marked FAILED during recovery: {}", id,
                    message(recoveryError));
        }
    }

    /** Builds only the snapshot slots the requested export type needs; unused slots stay empty. */
    private ExportSource buildSource(ExportScope scope, ExportType type, boolean baseline) {
        List<String> applications = materializations.findAll().stream()
                .map(row -> row.applicationCode().value()).distinct().sorted().toList();
        List<ExportSource.ApiArtifact> apis = List.of();
        List<ExportSource.TableArtifact> tables = List.of();
        List<ExportSource.DictionaryRow> rows = List.of();
        List<ExportSource.EntityView> entityViews = List.of();
        List<cn.org.openbanking.dcc.domain.ddl.DdlScript> scripts = List.of();
        Map<String, ExportSource.EntityView> views = new LinkedHashMap<>();
        if (type == ExportType.API_DOC) {
            apis = carriers(scope, TargetKind.API).stream().map(carrier -> {
                LogicalEntity entity = entity(carrier);
                views.putIfAbsent(entity.code().value() + "@" + entity.version(),
                        new ExportSource.EntityView(entity, dictionaries(entity)));
                return new ExportSource.ApiArtifact(carrier, entity, dictionaries(entity));
            }).toList();
        } else if (type == ExportType.DDL) {
            tables = carriers(scope, TargetKind.TABLE).stream().map(carrier -> {
                LogicalEntity entity = entity(carrier);
                views.putIfAbsent(entity.code().value() + "@" + entity.version(),
                        new ExportSource.EntityView(entity, dictionaries(entity)));
                return new ExportSource.TableArtifact(carrier, entity, dictionaries(entity));
            }).toList();
            scripts = scopedDdlScripts(scope);
        } else if (type == ExportType.DICTIONARY) {
            rows = dictionaryRows(scope);
        }
        entityViews = List.copyOf(views.values());
        return new ExportSource(scope, applications, rows, entityViews, apis, tables, scripts, baseline);
    }

    /** A DDL job may only target a range whose scripts and materializations all use the same dialect. */
    private void validateDdlDialect(String dialectCode, ExportScope scope) {
        List<Map<String, String>> mismatches = new ArrayList<>();
        for (Materialization carrier : carriers(scope, TargetKind.TABLE)) {
            if (!sameDialect(carrier.dialectCode(), dialectCode)) {
                mismatches.add(mismatch(carrier.targetName(), carrier.dialectCode(), "MATERIALIZATION"));
            }
        }
        for (DdlScript script : scopedDdlScripts(scope)) {
            if (!sameDialect(script.dialectCode(), dialectCode)) {
                mismatches.add(mismatch(script.targetRef(), script.dialectCode(), "DDL_SCRIPT"));
            }
        }
        if (!mismatches.isEmpty()) {
            throw new ValidationFailedException(
                    "DDL export dialect " + dialectCode + " does not match the scoped scripts/materializations",
                    Map.of("violations", List.of("dialect"), "dialect", dialectCode,
                            "mismatches", List.copyOf(mismatches)));
        }
    }

    private List<DdlScript> scopedDdlScripts(ExportScope scope) {
        if (ddlScripts == null) {
            return List.of();
        }
        return ddlScripts.findAll().stream()
                .filter(script -> scope.matchesApplication(script.applicationCode()))
                .filter(script -> scope.codes().isEmpty() || scope.matchesCode(script.targetRef())
                        || scope.matchesCode(script.entityCode()))
                .sorted(Comparator.comparing(DdlScript::applicationCode)
                        .thenComparing(DdlScript::targetRef)
                        .thenComparing(DdlScript::scriptVersion))
                .toList();
    }

    private static Map<String, String> mismatch(String target, String dialect, String source) {
        return Map.of("target", target, "dialect", dialect, "source", source);
    }

    private static boolean sameDialect(String left, String right) {
        return left != null && right != null && left.equalsIgnoreCase(right);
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

    private List<ExportSource.DictionaryRow> dictionaryRows(ExportScope scope) {
        List<DictionaryItem> items = dictionaries.search("", Integer.MAX_VALUE);
        if (!scope.codes().isEmpty()) {
            items = items.stream().filter(item -> scope.matchesCode(item.code().value())).toList();
        }
        if (scope.applicationCode() != null) {
            Set<String> allowed = dictionaryCodesOf(scope.applicationCode());
            items = items.stream().filter(item -> allowed.contains(item.code().value())).toList();
        }
        return items.stream()
                .map(item -> new ExportSource.DictionaryRow(group(item.code()), item,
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

    private List<Catalog.DialectView> dialectViews(ExportType type) {
        if (type != ExportType.DDL) {
            return List.of();
        }
        return dialects.all().stream()
                .map(dialect -> new Catalog.DialectView(dialect.code(), dialect.displayName()))
                .toList();
    }

    private static String message(RuntimeException error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }
}
