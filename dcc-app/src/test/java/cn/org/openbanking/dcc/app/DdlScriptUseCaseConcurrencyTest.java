package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.ddl.DdlScriptRenderer;
import cn.org.openbanking.dcc.app.ddl.DdlScriptUseCase;
import cn.org.openbanking.dcc.domain.ddl.DdlScript;
import cn.org.openbanking.dcc.domain.ddl.DdlScriptStore;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ConflictException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The version allocation is a read-modify-write loop; concurrent appends must not become 500s. */
class DdlScriptUseCaseConcurrencyTest {

    private static final TenantId TENANT = TenantId.of("11111111-1111-4111-8111-111111111111");

    @Test
    void concurrentAppendsRetryVersionCollisionsAndKeepVersionsContiguous() throws Exception {
        RacingStore store = new RacingStore(false);
        DdlScriptUseCase useCase = useCase(store);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
            Future<DdlScript> first = pool.submit(() -> {
                start.await();
                return useCase.recordUpgrade(entity("1.0.0"), materialization("1.0.0"),
                        entity("1.1.0"), materialization("1.1.0"));
            });
            Future<DdlScript> second = pool.submit(() -> {
                start.await();
                return useCase.recordUpgrade(entity("1.1.0"), materialization("1.1.0"),
                        entity("1.2.0"), materialization("1.2.0"));
            });
            start.countDown();

            assertThat(first.get(10, TimeUnit.SECONDS).scriptVersion()).isIn("V001", "V002");
            assertThat(second.get(10, TimeUnit.SECONDS).scriptVersion()).isIn("V001", "V002");
        } finally {
            pool.shutdownNow();
        }

        assertThat(store.findByTarget("crm", "crm.customer"))
                .extracting(DdlScript::scriptVersion).containsExactly("V001", "V002");
    }

    @Test
    void exhaustedVersionRetriesSurfaceAsConflictNotGenerationFailure() {
        RacingStore store = new RacingStore(true);

        ConflictException error = catchThrowableOfType(
                () -> useCase(store).recordCreate(entity("1.0.0"), materialization("1.0.0")),
                ConflictException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.CONFLICT);
        assertThat(store.saveAttempts()).isEqualTo(3);
    }

    private static DdlScriptUseCase useCase(DdlScriptStore store) {
        DdlScriptRenderer renderer = new DdlScriptRenderer() {
            @Override
            public Rendered renderCreate(LogicalEntity entity, Materialization materialization, String dialectCode) {
                return new Rendered("CREATE TABLE crm.customer (id varchar(36));", "CREATE TABLE crm.customer");
            }

            @Override
            public Rendered renderAlter(LogicalEntity from, Materialization previous, LogicalEntity to,
                                        Materialization next, String dialectCode) {
                return new Rendered("ALTER TABLE crm.customer ADD COLUMN nickname varchar(64);",
                        "ALTER TABLE crm.customer");
            }
        };
        return new DdlScriptUseCase(store, renderer, UUID::randomUUID,
                Clock.fixed(Instant.parse("2026-12-09T00:00:00Z"), ZoneOffset.UTC), () -> TENANT);
    }

    private static LogicalEntity entity(String version) {
        LogicalEntity entity = mock(LogicalEntity.class);
        when(entity.version()).thenReturn(SemVer.parse(version));
        return entity;
    }

    private static Materialization materialization(String version) {
        return Materialization.restore(UUID.randomUUID(), new Code("customer"), SemVer.parse(version),
                new Code("crm"), TargetKind.TABLE, "crm.customer", List.of(), List.of());
    }

    /**
     * Blocks the first two reads so both writers observe the same empty history, then enforces the
     * same (target, script_version) unique key the database has.
     */
    private static final class RacingStore implements DdlScriptStore {

        private final Map<String, DdlScript> changes = new LinkedHashMap<>();
        private final Map<String, DdlScript> versions = new LinkedHashMap<>();
        private final Object lock = new Object();
        private final CyclicBarrier barrier = new CyclicBarrier(2);
        private final AtomicInteger reads = new AtomicInteger();
        private final AtomicInteger saves = new AtomicInteger();
        private final boolean alwaysConflict;

        RacingStore(boolean alwaysConflict) {
            this.alwaysConflict = alwaysConflict;
        }

        @Override
        public DdlScript save(DdlScript script) {
            saves.incrementAndGet();
            if (alwaysConflict) {
                throw new DuplicateKeyException("simulated version collision");
            }
            synchronized (lock) {
                DdlScript sameChange = changes.get(changeKey(script));
                if (sameChange != null) {
                    return sameChange;
                }
                if (versions.containsKey(versionKey(script))) {
                    throw new DuplicateKeyException("duplicate script version: " + script.scriptVersion());
                }
                changes.put(changeKey(script), script);
                versions.put(versionKey(script), script);
                return script;
            }
        }

        @Override
        public List<DdlScript> findByTarget(String applicationCode, String targetRef) {
            List<DdlScript> snapshot;
            synchronized (lock) {
                snapshot = changes.values().stream()
                        .filter(script -> script.applicationCode().equals(applicationCode))
                        .filter(script -> script.targetRef().equals(targetRef))
                        .sorted(Comparator.comparing(DdlScript::scriptVersion))
                        .toList();
            }
            if (!alwaysConflict && reads.getAndIncrement() < 2) {
                awaitBarrier();
            }
            return snapshot;
        }

        @Override
        public List<DdlScript> findAll() {
            synchronized (lock) {
                return List.copyOf(changes.values());
            }
        }

        int saveAttempts() {
            return saves.get();
        }

        private void awaitBarrier() {
            try {
                barrier.await(10, TimeUnit.SECONDS);
            } catch (Exception error) {
                throw new IllegalStateException("concurrent test barrier failed", error);
            }
        }

        private static String changeKey(DdlScript script) {
            return script.applicationCode() + "/" + script.targetRef() + "/" + script.entityCode() + "/"
                    + script.fromVersion() + "/" + script.toVersion();
        }

        private static String versionKey(DdlScript script) {
            return script.applicationCode() + "/" + script.targetRef() + "/" + script.scriptVersion();
        }
    }
}
