package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.export.ExportHandler;
import cn.org.openbanking.dcc.app.export.ExportHandlerRegistry;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.ExportUseCase;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.app.support.AppFixture;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.export.ExportFileStore;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportJob;
import cn.org.openbanking.dcc.domain.export.ExportJobStore;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.export.ExportStatus;
import cn.org.openbanking.dcc.domain.export.ExportType;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.ConflictException;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.RateLimitedException;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** Tenant-scoped export use case: catalog, validation, async execution and download guards. */
class ExportUseCaseTest {

    @TempDir
    Path tempDir;

    private final AppFixture fixture = new AppFixture();
    private final AtomicReference<TenantId> current = new AtomicReference<>(fixture.tenants.current());
    private final FakeJobStore jobs = new FakeJobStore(current);
    private final AtomicReference<String> lastDialect = new AtomicReference<>();
    private final AtomicReference<Boolean> lastBaseline = new AtomicReference<>();

    @Test
    void catalogListsThreeTypesFormatsTemplatesApplicationsAndCounts() {
        ExportUseCase useCase = useCase(Runnable::run, scope -> rendered("api.md"));

        ExportUseCase.Catalog catalog = useCase.catalog();

        assertThat(catalog.types()).extracting(ExportUseCase.Catalog.TypeView::type)
                .containsExactly(ExportType.API_DOC, ExportType.DICTIONARY, ExportType.DDL);
        assertThat(catalog.formats()).extracting(ExportUseCase.Catalog.FormatView::format)
                .containsExactly(ExportFormat.MARKDOWN, ExportFormat.HTML, ExportFormat.DOCX,
                        ExportFormat.XLSX, ExportFormat.SQL);
        assertThat(catalog.templates()).extracting(ExportUseCase.Catalog.TemplateView::code)
                .containsExactly("default-api-doc", "default-dictionary", "default-ddl");
        assertThat(catalog.applications()).extracting(ExportUseCase.Catalog.ApplicationView::code)
                .containsExactly("crm");
        assertThat(catalog.counts().dictionaries()).isEqualTo(3);
        assertThat(catalog.counts().entities()).isEqualTo(1);
        assertThat(catalog.counts().apis()).isEqualTo(1);
        assertThat(catalog.types().stream().filter(type -> type.type() == ExportType.DDL).findFirst()
                .orElseThrow().dialects()).extracting(ExportUseCase.Catalog.DialectView::code)
                .containsExactly("MYSQL", "POSTGRESQL");
        assertThat(catalog.types().get(0).dialects()).isEmpty();

        ExportUseCase.Catalog filtered = useCase.catalog("crm");
        assertThat(filtered.counts().apis()).isEqualTo(1);
        assertThat(useCase.catalog("absent").counts()).isEqualTo(new ExportUseCase.Catalog.Counts(0, 0, 0));
    }

    @Test
    void invalidFormatTypeTemplateAndDialectAreValidationFailed() {
        ExportUseCase useCase = useCase(Runnable::run, scope -> rendered("api.md"));

        assertThatThrownBy(() -> create(useCase, "API_DOC", "XLSX", null, null, null, null))
                .isInstanceOf(ValidationFailedException.class)
                .extracting(error -> ((DomainException) error).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(() -> create(useCase, "DICTIONARY", "MARKDOWN", null, null, null, null))
                .isInstanceOf(ValidationFailedException.class);
        assertThat(create(useCase, "DDL", "SQL", null, "mysql_app", null, "MYSQL").dialectCode())
                .isEqualTo("MYSQL");
        assertThatThrownBy(() -> create(useCase, "API_DOC", "MARKDOWN", "custom", null, null, null))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> create(useCase, "NOPE", "MARKDOWN", null, null, null, null))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> create(useCase, "DDL", "SQL", null, null, null, "DB2"))
                .isInstanceOf(ValidationFailedException.class)
                .satisfies(error -> assertThat(((DomainException) error).details())
                        .containsEntry("supported", List.of("MYSQL", "POSTGRESQL")));
    }

    @Test
    void baselineIsDdlOnlyAndDefaultsToFalse() {
        ExportUseCase useCase = useCase(Runnable::run, scope -> rendered("api.md"));
        ExportUseCase.Catalog catalog = useCase.catalog();
        assertThat(catalog.types().stream().filter(type -> type.type() == ExportType.DDL).findFirst()
                .orElseThrow().baselineSupported()).isTrue();
        assertThat(catalog.types().get(0).baselineSupported()).isFalse();

        assertThatThrownBy(() -> create(useCase, "API_DOC", "MARKDOWN", null, null, null, null, true))
                .isInstanceOf(ValidationFailedException.class)
                .satisfies(error -> {
                    assertThat(((DomainException) error).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(((DomainException) error).details()).containsEntry("violations", List.of("baseline"));
                });

        ExportJob job = create(useCase, "DDL", "SQL", null, null, null, null, true);
        assertThat(job.baseline()).isTrue();
        assertThat(useCase.get(job.id()).baseline()).isTrue();
        assertThat(lastBaseline.get()).isTrue();

        assertThat(create(useCase, "DDL", "SQL", null, null, null, null, null).baseline()).isFalse();
    }

    @Test
    void ddlJobKeepsDialectCodeAndRendersWithIt() {
        DeferredExecutor executor = new DeferredExecutor();
        ExportUseCase useCase = useCase(executor, scope -> rendered("api.md"));

        ExportJob job = create(useCase, "DDL", "SQL", null, "mysql_app", null, "mysql");

        assertThat(job.dialectCode()).isEqualTo("MYSQL");
        executor.runAll();
        assertThat(lastDialect.get()).isEqualTo("MYSQL");
        assertThat(useCase.get(job.id()).dialectCode()).isEqualTo("MYSQL");
    }

    @Test
    void ddlExportRejectsDialectMismatchAndListsEveryMismatchedTarget() {
        ExportUseCase useCase = useCase(Runnable::run, scope -> rendered("api.md"));
        fixture.materializations.save(materialization("mysql_app", "mysql-table", TargetKind.TABLE,
                "mysql_app.customer", "MYSQL"));

        ValidationFailedException error = catchThrowableOfType(
                () -> create(useCase, "DDL", "SQL", null, "mysql_app", null, "POSTGRESQL"),
                ValidationFailedException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThat(error.details()).containsEntry("dialect", "POSTGRESQL");
        assertThat((List<?>) error.details().get("mismatches"))
                .extracting(item -> ((Map<?, ?>) item).get("target"),
                        item -> ((Map<?, ?>) item).get("dialect"))
                .containsExactly(org.assertj.core.groups.Tuple.tuple("mysql_app.customer", "MYSQL"));

        ExportJob job = create(useCase, "DDL", "SQL", null, "mysql_app", null, "MYSQL");
        assertThat(job.dialectCode()).isEqualTo("MYSQL");
    }

    @Test
    void createPersistsPendingJobAndWritesFileWhenExecutorRuns() throws Exception {
        DeferredExecutor executor = new DeferredExecutor();
        ExportUseCase useCase = useCase(executor, scope -> rendered("api.md"));

        ExportJob pending = create(useCase, "API_DOC", "MARKDOWN", null, "crm", List.of("POST /customers"), null);
        assertThat(pending.status()).isEqualTo(ExportStatus.PENDING);
        assertThat(pending.scope().applicationCode()).isEqualTo("crm");
        assertThatThrownBy(() -> useCase.file(pending.id()))
                .isInstanceOf(ConflictException.class)
                .extracting(error -> ((DomainException) error).errorCode()).isEqualTo(ErrorCode.CONFLICT);

        executor.runAll();
        ExportJob done = useCase.get(pending.id());
        assertThat(done.status()).isEqualTo(ExportStatus.SUCCEEDED);
        assertThat(done.fileName()).endsWith("-api.md");
        assertThat(Files.readString(useCase.file(done.id()).path())).contains("rendered");
        assertThat(useCase.list()).extracting(ExportJob::id).containsExactly(pending.id());
    }

    @Test
    void rejectedSubmissionMarksTheJobFailedAndReturnsRateLimited() {
        ExportUseCase useCase = useCase(task -> {
            throw new RejectedExecutionException("queue is full");
        }, scope -> rendered("api.md"));

        assertThatThrownBy(() -> create(useCase, "API_DOC", "MARKDOWN", null, "crm", null, null))
                .isInstanceOf(RateLimitedException.class)
                .extracting(error -> ((DomainException) error).errorCode()).isEqualTo(ErrorCode.RATE_LIMITED);

        assertThat(jobs.findAll()).singleElement().satisfies(job -> {
            assertThat(job.status()).isEqualTo(ExportStatus.FAILED);
            assertThat(job.error()).isEqualTo("export queue is full");
            assertThat(job.fileName()).isNull();
        });
    }

    @Test
    void anAlreadyFinishedJobIsNotOverwrittenByALateTransition() {
        ExportUseCase useCase = useCase(Runnable::run, scope -> rendered("api.md"));
        ExportJob job = create(useCase, "API_DOC", "MARKDOWN", null, "crm", null, null);

        assertThat(jobs.succeed(job.id(), "late.md")).isFalse();
        assertThat(jobs.fail(job.id(), "late failure")).isFalse();
        assertThat(jobs.start(job.id())).isFalse();
        assertThat(useCase.get(job.id())).extracting(ExportJob::status, ExportJob::fileName, ExportJob::error)
                .containsExactly(ExportStatus.SUCCEEDED, job.id() + "-api.md", null);
    }

    @Test
    void failedRenderIsRecordedWithoutEscapingTheExecutor() {
        DeferredExecutor executor = new DeferredExecutor();
        ExportUseCase useCase = useCase(executor, scope -> {
            throw new IllegalStateException("render exploded");
        });

        ExportJob pending = create(useCase, "DICTIONARY", "XLSX", null, null, null, null);
        executor.runAll();

        ExportJob failed = useCase.get(pending.id());
        assertThat(failed.status()).isEqualTo(ExportStatus.FAILED);
        assertThat(failed.error()).contains("render exploded");
        assertThat(failed.fileName()).isNull();
        assertThatThrownBy(() -> useCase.file(failed.id())).isInstanceOf(ConflictException.class);
    }

    @Test
    void anotherTenantCannotSeeOrDownloadTheJob() {
        ExportUseCase useCase = useCase(Runnable::run, scope -> rendered("api.md"));
        ExportJob job = create(useCase, "API_DOC", "HTML", null, null, null, null);

        current.set(TenantId.of("22222222-2222-4222-8222-222222222222"));

        assertThat(useCase.list()).isEmpty();
        assertThatThrownBy(() -> useCase.get(job.id())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> useCase.file(job.id())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void taskRunsInBackgroundAndCanBePolledToSucceeded() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        TaskExecutor executor = new SimpleAsyncTaskExecutor("export-test-");
        ExportUseCase useCase = useCase(executor, scope -> {
            started.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("release timeout");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
            return rendered("poll.txt");
        });

        ExportJob pending = create(useCase, "DDL", "SQL", null, null, null, null);
        assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(useCase.get(pending.id()).status()).isIn(ExportStatus.PENDING, ExportStatus.RUNNING);
        release.countDown();

        ExportJob finished = poll(useCase, pending.id());
        assertThat(finished.status()).isEqualTo(ExportStatus.SUCCEEDED);
        assertThat(Files.readString(useCase.file(finished.id()).path())).contains("rendered");
    }

    private static ExportJob poll(ExportUseCase useCase, UUID id) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        ExportJob job = useCase.get(id);
        while (job.status() != ExportStatus.SUCCEEDED && job.status() != ExportStatus.FAILED
                && System.nanoTime() < deadline) {
            Thread.sleep(10);
            job = useCase.get(id);
        }
        return job;
    }

    private ExportJob create(ExportUseCase useCase, String type, String format, String template, String application,
                             List<String> codes, String dialect) {
        return create(useCase, type, format, template, application, codes, dialect, null);
    }

    private ExportJob create(ExportUseCase useCase, String type, String format, String template, String application,
                             List<String> codes, String dialect, Boolean baseline) {
        return useCase.create(new ExportUseCase.Command(type, format, template, application, codes, dialect, baseline));
    }

    private ExportUseCase useCase(TaskExecutor executor, Function<ExportScope, RenderedExport> beforeRender) {
        fixture.materializations.save(materialization("api", TargetKind.API, "POST /customers"));
        fixture.materializations.save(materialization("table", TargetKind.TABLE, "crm.customer"));
        ExportHandlerRegistry registry = new ExportHandlerRegistry(List.of(
                handler(ExportType.API_DOC, ExportFormat.MARKDOWN, beforeRender, null),
                handler(ExportType.API_DOC, ExportFormat.HTML, beforeRender, null),
                handler(ExportType.API_DOC, ExportFormat.DOCX, beforeRender, null),
                handler(ExportType.DICTIONARY, ExportFormat.XLSX, beforeRender, null),
                handler(ExportType.DDL, ExportFormat.SQL, beforeRender, lastDialect)));
        ExportFileStore files = new ExportFileStore() {
            @Override
            public String save(String fileName, byte[] content) {
                try {
                    return Files.write(resolvePath(fileName), content).toString();
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            public String resolve(String fileName) {
                return resolvePath(fileName).toString();
            }

            private Path resolvePath(String fileName) {
                return tempDir.resolve(fileName);
            }
        };
        return new ExportUseCase(jobs, registry, files, fixture.materializations, fixture.dictionaries,
                fixture.entities, fixture.counts, fixture.concepts, () -> UUID.randomUUID(), current::get,
                executor, registry());
    }

    private ExportHandler handler(ExportType type, ExportFormat format,
                                         Function<ExportScope, RenderedExport> beforeRender,
                                         AtomicReference<String> dialectSink) {
        return new ExportHandler() {
            @Override
            public ExportType type() {
                return type;
            }

            @Override
            public ExportFormat format() {
                return format;
            }

            @Override
            public boolean baselineSupported() {
                return type == ExportType.DDL;
            }

            @Override
            public RenderedExport render(ExportSource source, String dialectCode) {
                if (dialectSink != null) {
                    dialectSink.set(dialectCode);
                }
                lastBaseline.set(source.baseline());
                return beforeRender.apply(source.scope());
            }
        };
    }

    private static DialectRegistry registry() {
        return new DialectRegistry(List.of(dialect("MYSQL"), dialect("POSTGRESQL")));
    }

    private static SqlDialect dialect(String code) {
        return new SqlDialect() {
            @Override
            public String code() {
                return code;
            }

            @Override
            public String displayName() {
                return code;
            }

            @Override
            public String quote(String identifier) {
                return "\"" + identifier + "\"";
            }

            @Override
            public String columnType(DataType type, Integer length, Integer precision, Integer scale) {
                return "varchar";
            }

            @Override
            public String tableSuffix(String schema, String table) {
                return "";
            }
        };
    }

    private Materialization materialization(String suffix, TargetKind kind, String targetName) {
        return materialization("crm", suffix, kind, targetName, Materialization.DEFAULT_DIALECT);
    }

    private Materialization materialization(String application, String suffix, TargetKind kind,
                                            String targetName, String dialectCode) {
        List<FieldMapping> mappings = List.of(
                FieldMapping.of(fixture.idField, "id", null, null, null, Masking.NONE, false),
                FieldMapping.of(fixture.mobileField, "mobile", 32, null, null, Masking.PARTIAL, false));
        return Materialization.restore(UUID.nameUUIDFromBytes(suffix.getBytes()), fixture.customerCode,
                SemVer.parse("1.1.0"), new Code(application), kind, targetName, mappings, List.of(), null, dialectCode);
    }

    private static RenderedExport rendered(String fileName) {
        return new RenderedExport(fileName, "rendered content".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static final class DeferredExecutor implements TaskExecutor {

        private final List<Runnable> tasks = new ArrayList<>();

        @Override
        public void execute(Runnable task) {
            tasks.add(task);
        }

        void runAll() {
            List<Runnable> pending = List.copyOf(tasks);
            tasks.clear();
            pending.forEach(Runnable::run);
        }
    }

    private static final class FakeJobStore implements ExportJobStore {

        private final Map<UUID, ExportJob> rows = new LinkedHashMap<>();
        private final AtomicReference<TenantId> current;

        FakeJobStore(AtomicReference<TenantId> current) {
            this.current = current;
        }

        @Override
        public ExportJob save(ExportJob job) {
            if (!job.tenant().equals(current.get())) {
                throw new ValidationFailedException("Job tenant does not match", "tenant");
            }
            rows.put(job.id(), job);
            return job;
        }

        @Override
        public Optional<ExportJob> findById(UUID id) {
            return Optional.ofNullable(rows.get(id))
                    .filter(job -> job.tenant().equals(current.get()));
        }

        @Override
        public List<ExportJob> findAll() {
            return rows.values().stream()
                    .filter(job -> job.tenant().equals(current.get()))
                    .toList();
        }

        @Override
        public boolean start(UUID id) {
            ExportJob job = visible(id);
            if (job == null || job.status() != ExportStatus.PENDING) {
                return false;
            }
            rows.put(id, job.start());
            return true;
        }

        @Override
        public boolean succeed(UUID id, String fileName) {
            ExportJob job = visible(id);
            if (job == null || job.status() != ExportStatus.RUNNING) {
                return false;
            }
            rows.put(id, job.succeed(fileName));
            return true;
        }

        @Override
        public boolean fail(UUID id, String message) {
            ExportJob job = visible(id);
            if (job == null || job.status() != ExportStatus.RUNNING) {
                return false;
            }
            rows.put(id, job.fail(message));
            return true;
        }

        @Override
        public boolean failPending(UUID id, String message) {
            ExportJob job = visible(id);
            if (job == null || job.status() != ExportStatus.PENDING) {
                return false;
            }
            rows.put(id, ExportJob.restore(job.id(), job.tenant(), job.type(), job.format(), job.scope(),
                    job.dialectCode(), job.baseline(), ExportStatus.FAILED, null, message, job.createdAt()));
            return true;
        }

        @Override
        public List<ExportJob> findPendingForRecovery(int limit) {
            return rows.values().stream()
                    .filter(job -> job.status() == ExportStatus.PENDING)
                    .limit(limit)
                    .toList();
        }

        @Override
        public List<ExportJob> findRunningStartedBefore(Instant startedBefore) {
            return rows.values().stream()
                    .filter(job -> job.status() == ExportStatus.RUNNING && job.createdAt().isBefore(startedBefore))
                    .toList();
        }

        @Override
        public boolean failForRecovery(UUID id, ExportStatus expected, String message) {
            ExportJob job = rows.get(id);
            if (job == null || job.status() != expected) {
                return false;
            }
            rows.put(id, ExportJob.restore(job.id(), job.tenant(), job.type(), job.format(), job.scope(),
                    job.dialectCode(), job.baseline(), ExportStatus.FAILED, null, message, job.createdAt()));
            return true;
        }

        private ExportJob visible(UUID id) {
            ExportJob job = rows.get(id);
            return job != null && job.tenant().equals(current.get()) ? job : null;
        }
    }
}
