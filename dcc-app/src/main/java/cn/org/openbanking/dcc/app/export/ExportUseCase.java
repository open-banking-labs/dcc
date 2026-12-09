package cn.org.openbanking.dcc.app.export;

import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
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
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.ConflictException;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.core.task.TaskExecutor;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** One use case shared by REST: capability catalog, async job lifecycle and local file lookup. */
public class ExportUseCase {

    public record Command(String type, String format, String templateCode, String applicationCode,
                          List<String> codes, String dialect) {
    }

    public record FileRef(Path path, String fileName) {
    }

    public record Catalog(List<TypeView> types, List<FormatView> formats, List<TemplateView> templates,
                          List<ApplicationView> applications, Counts counts) {

        public record TypeView(ExportType type, List<ExportFormat> formats, List<DialectView> dialects,
                               String templateCode) {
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
    private final ExportRenderer renderer;
    private final ExportFileStore files;
    private final MaterializationStore materializations;
    private final DictionaryRepository dictionaries;
    private final EntityRepository entities;
    private final IdGenerator ids;
    private final TenantProvider tenants;
    private final TaskExecutor executor;
    private final DialectRegistry dialects;

    public ExportUseCase(ExportJobStore jobs, ExportRenderer renderer, ExportFileStore files,
                         MaterializationStore materializations, DictionaryRepository dictionaries,
                         EntityRepository entities, IdGenerator ids, TenantProvider tenants,
                         TaskExecutor executor, DialectRegistry dialects) {
        this.jobs = jobs;
        this.renderer = renderer;
        this.files = files;
        this.materializations = materializations;
        this.dictionaries = dictionaries;
        this.entities = entities;
        this.ids = ids;
        this.tenants = tenants;
        this.executor = executor;
        this.dialects = dialects;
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
                java.util.Arrays.stream(ExportType.values())
                        .map(type -> new Catalog.TypeView(type, type.formats(), dialectViews(type),
                                type.templateCode()))
                        .toList(),
                java.util.Arrays.stream(ExportFormat.values())
                        .map(format -> new Catalog.FormatView(format, format.extension(), format.mediaType()))
                        .toList(),
                java.util.Arrays.stream(ExportType.values())
                        .map(type -> new Catalog.TemplateView(type.templateCode(), type, type.formats()))
                        .toList(),
                applicationViews,
                new Catalog.Counts(dictionaryCount, entityCodes.size(), apiCount));
    }

    /** Persists the PENDING job, then hands execution to the background executor. */
    public ExportJob create(Command command) {
        ExportType type = parse(ExportType.class, command.type(), "type");
        ExportFormat format = parse(ExportFormat.class, command.format(), "format");
        if (!type.formats().contains(format)) {
            throw new ValidationFailedException("format " + format + " is not supported for " + type, "format");
        }
        String dialectCode = ExportJob.DEFAULT_DIALECT;
        if (type == ExportType.DDL) {
            String requested = command.dialect() == null || command.dialect().isBlank()
                    ? ExportJob.DEFAULT_DIALECT : command.dialect();
            dialectCode = dialects.require(requested).code();
        }
        if (command.templateCode() != null && !command.templateCode().isBlank()
                && !command.templateCode().equals(type.templateCode())) {
            throw new ValidationFailedException("templateCode is invalid for " + type, "templateCode");
        }
        ExportScope scope = ExportScope.of(command.applicationCode(), command.codes());
        TenantId tenant = tenants.current();
        ExportJob job = ExportJob.create(ids.next(), tenant, type, format, scope, dialectCode, Instant.now());
        jobs.save(job);
        executor.execute(() -> execute(job));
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
        ExportJob running;
        try {
            running = jobs.save(job.start());
        } catch (RuntimeException error) {
            jobs.save(ExportJob.restore(job.id(), job.tenant(), job.type(), job.format(), job.scope(),
                    job.dialectCode(), ExportStatus.FAILED, null, message(error), job.createdAt()));
            return;
        }
        try {
            RenderedExport rendered = switch (job.type()) {
                case API_DOC -> renderer.renderApiDoc(job.scope(), job.format());
                case DICTIONARY -> renderer.renderDictionary(job.scope());
                case DDL -> renderer.renderDdl(job.scope(), job.dialectCode());
            };
            String fileName = job.id() + "-" + rendered.fileName();
            files.save(fileName, rendered.bytes());
            jobs.save(running.succeed(fileName));
        } catch (RuntimeException error) {
            jobs.save(running.fail(message(error)));
        }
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

    private static <T extends Enum<T>> T parse(Class<T> type, String value, String path) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(path + " is required", path);
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new ValidationFailedException(path + " is invalid: " + value, path);
        }
    }
}
