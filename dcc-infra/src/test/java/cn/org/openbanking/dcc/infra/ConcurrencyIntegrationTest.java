package cn.org.openbanking.dcc.infra;

import cn.org.openbanking.dcc.domain.artifact.Artifact;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationDigest;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.platform.QuotaExceededException;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.infra.PersistenceTestApplication.FixedTenantProvider;
import cn.org.openbanking.dcc.infra.persistence.JdbcArtifactStore;
import cn.org.openbanking.dcc.infra.persistence.JdbcQuotaGuard;
import cn.org.openbanking.dcc.infra.persistence.JpaMaterializationRepository;
import cn.org.openbanking.dcc.infra.persistence.entity.LogicalEntityRow;
import cn.org.openbanking.dcc.infra.persistence.repo.LogicalEntityJpaRepository;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static cn.org.openbanking.dcc.infra.PersistenceTestApplication.FixedTenantProvider.TENANT_A;
import static org.assertj.core.api.Assertions.assertThat;

/** L2 row version and tenant-row lock close the two check-then-write races against the real H2 schema. */
@SpringBootTest
class ConcurrencyIntegrationTest {
    @Autowired private PlatformTransactionManager transactions;
    @Autowired private LogicalEntityJpaRepository identities;
    @Autowired private JdbcQuotaGuard guard;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private FixedTenantProvider tenants;
    @Autowired private JpaMaterializationRepository materializations;
    @Autowired private JdbcArtifactStore artifacts;

    @Test
    void concurrentMaterializationUpgradesConflictAndKeepOneCarrier() throws Exception {
        tenants.set(TENANT_A);
        Code application = new Code("crm");
        String targetName = "concurrent_" + UUID.randomUUID().toString().substring(0, 8);
        Materialization seed = Materialization.restore(UUID.randomUUID(), new Code("customer"),
                SemVer.parse("1.1.0"), application, TargetKind.TABLE, targetName,
                List.of(FieldMapping.of(new Code("customer.id"), "id", null, null, null, Masking.NONE, false)),
                List.of(), null, "POSTGRESQL");
        materializations.save(seed);
        artifacts.save(Artifact.create(UUID.randomUUID(), tenants.current(), seed.id(), TargetKind.TABLE,
                application.value() + "." + targetName, MaterializationDigest.of(seed), Instant.now()));

        CountDownLatch bothRead = new CountDownLatch(2);
        CountDownLatch newerCommitted = new CountDownLatch(1);
        TransactionTemplate transaction = new TransactionTemplate(transactions);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Object olderOutcome;
        Object newerOutcome;
        try {
            Future<Object> older = pool.submit(() -> transaction.execute(status -> {
                Materialization previous = requireTarget(application, targetName);
                bothRead.countDown();
                await(newerCommitted);
                return upgrade(previous, "1.2.0");
            }));
            Future<Object> newer = pool.submit(() -> {
                try {
                    return transaction.execute(status -> {
                        Materialization previous = requireTarget(application, targetName);
                        bothRead.countDown();
                        await(bothRead);
                        return upgrade(previous, "1.3.0");
                    });
                } finally {
                    newerCommitted.countDown();
                }
            });
            olderOutcome = result(older);
            newerOutcome = result(newer);
        } finally {
            pool.shutdownNow();
        }

        assertThat(newerOutcome).isEqualTo("1.3.0");
        assertThat(olderOutcome).isInstanceOf(Throwable.class);
        Throwable conflict = (Throwable) olderOutcome;
        assertThat(conflict).isInstanceOfAny(OptimisticLockingFailureException.class, OptimisticLockException.class);
        assertThat(isOptimisticLock(conflict)).isTrue();
        assertThat(jdbc.queryForObject("select entity_version from materialization where id = ?",
                String.class, seed.id())).isEqualTo("1.3.0");
        assertThat(jdbc.queryForObject("select row_version from materialization where id = ?",
                Long.class, seed.id())).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from artifact where materialization_id = ?",
                Integer.class, seed.id())).isEqualTo(1);
        Materialization persisted = materializations.findById(seed.id()).orElseThrow();
        assertThat(jdbc.queryForObject("select content_hash from artifact where materialization_id = ?",
                String.class, seed.id())).isEqualTo(MaterializationDigest.of(persisted));
    }

    private Materialization requireTarget(Code application, String targetName) {
        return materializations.findByTarget(application, TargetKind.TABLE, targetName).orElseThrow();
    }

    private Object upgrade(Materialization previous, String entityVersion) {
        Materialization upgraded = Materialization.restore(previous.id(), previous.entityCode(),
                SemVer.parse(entityVersion), previous.applicationCode(), previous.targetKind(), previous.targetName(),
                previous.fieldMappings(), previous.omittedFields(), previous.placement(), previous.dialectCode());
        Materialization saved = materializations.update(upgraded);
        artifacts.save(Artifact.create(UUID.randomUUID(), tenants.current(), saved.id(), saved.targetKind(),
                saved.applicationCode().value() + "." + saved.targetName(), MaterializationDigest.of(saved),
                Instant.now()));
        return saved.entityVersion().toString();
    }

    @Test
    void concurrentSavesOfSameRowRaiseOptimisticLockException() throws Exception {
        tenants.set(TENANT_A);
        UUID id = UUID.randomUUID();
        jdbc.update("insert into logical_entity (id, tenant_id, code, concept_code, name, status, current_version) "
                        + "values (?, ?, ?, 'customer', 'before', 'DRAFT', '1.0.0')",
                id, TENANT_A.value(), "optimistic." + id);
        var transaction = new TransactionTemplate(transactions);
        var barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Object> outcomes;
        try {
            var first = pool.submit(() -> save(transaction, barrier, id, "first"));
            var second = pool.submit(() -> save(transaction, barrier, id, "second"));
            outcomes = List.of(result(first), result(second));
        } finally {
            pool.shutdownNow();
        }
        assertThat(outcomes).anyMatch(Boolean.TRUE::equals);
        assertThat(outcomes).anyMatch(outcome -> outcome instanceof Throwable error && isOptimisticLock(error));
        assertThat(jdbc.queryForObject("select row_version from logical_entity where id = ?", Long.class, id))
                .isEqualTo(1L);
    }

    @Test
    void onlyOneOfTwoConcurrentCreatorsGetsTheLastSlot() throws Exception {
        UUID tenantId = UUID.randomUUID();
        tenants.set(new TenantId(tenantId));
        String planCode = "race.plan." + tenantId;
        jdbc.update("insert into tenant (id, code, name, status, plan_code) values (?, ?, ?, 'ACTIVE', ?)",
                tenantId, "race.tenant." + tenantId, "Race tenant", planCode);
        jdbc.update("insert into plan (code, name, max_entities, max_calls_per_month, monthly_price_cents) "
                + "values (?, 'Race', 1, 10, 0)", planCode);
        var firstChecked = new CountDownLatch(1);
        var secondStarted = new CountDownLatch(1);
        var transaction = new TransactionTemplate(transactions);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> transaction.execute(status -> {
                guard.assertCanCreateEntity();
                firstChecked.countDown();
                await(secondStarted);
                insertEntity(tenantId);
                return Boolean.TRUE;
            }));
            var second = pool.submit(() -> {
                await(firstChecked);
                secondStarted.countDown();
                return transaction.execute(status -> {
                    guard.assertCanCreateEntity();
                    insertEntity(tenantId);
                    return Boolean.TRUE;
                });
            });
            assertThat(result(first)).isEqualTo(Boolean.TRUE);
            assertThat(result(second)).isInstanceOf(QuotaExceededException.class);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select count(*) from logical_entity where tenant_id = ?",
                Integer.class, tenantId)).isEqualTo(1);
    }

    private Object save(TransactionTemplate transaction, CyclicBarrier barrier, UUID id, String name) {
        return transaction.execute(status -> {
            LogicalEntityRow row = identities.findById(id).orElseThrow();
            await(barrier);
            row.setName(name);
            identities.saveAndFlush(row);
            return Boolean.TRUE;
        });
    }

    private void insertEntity(UUID tenantId) {
        jdbc.update("insert into logical_entity (id, tenant_id, code, concept_code, name, status, current_version) "
                        + "values (?, ?, ?, 'customer', 'race', 'DRAFT', '1.0.0')",
                UUID.randomUUID(), tenantId, "race.entity." + UUID.randomUUID());
    }

    private static boolean isOptimisticLock(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof OptimisticLockException || current instanceof OptimisticLockingFailureException) {
                return true;
            }
        }
        return false;
    }

    private static void await(Object coordination) {
        try {
            if (coordination instanceof CountDownLatch latch) {
                if (!latch.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting for the other creator");
                }
            } else {
                ((CyclicBarrier) coordination).await();
            }
        } catch (Exception error) {
            throw new IllegalStateException("Concurrent threads did not synchronize", error);
        }
    }

    private static Object result(Future<?> future) {
        try {
            return future.get(15, TimeUnit.SECONDS);
        } catch (ExecutionException error) {
            return error.getCause();
        } catch (Exception error) {
            throw new AssertionError("Concurrent operation did not finish", error);
        }
    }
}
