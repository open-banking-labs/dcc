package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.app.ddl.DdlScriptRenderer;
import cn.org.openbanking.dcc.app.ddl.DdlScriptUseCase;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import cn.org.openbanking.dcc.domain.artifact.Artifact;
import cn.org.openbanking.dcc.domain.artifact.ArtifactStore;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.ddl.DdlScript;
import cn.org.openbanking.dcc.domain.ddl.DdlScriptStore;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.Partitioning;
import cn.org.openbanking.dcc.domain.materialize.Sharding;
import cn.org.openbanking.dcc.domain.materialize.TablePlacement;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.DictionaryConstraint;
import cn.org.openbanking.dcc.domain.model.EntityView;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.model.ModelReferences;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import cn.org.openbanking.dcc.generator.dialect.MySqlDialect;
import cn.org.openbanking.dcc.generator.dialect.OceanBaseDialect;
import cn.org.openbanking.dcc.generator.dialect.OracleDialect;
import cn.org.openbanking.dcc.generator.dialect.PostgreSqlDialect;
import cn.org.openbanking.dcc.generator.dialect.TiDbDialect;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** End-to-end P1: materialize, upgrade, record three scripts, then export the migration history. */
class DdlMigrationHistoryTest {

    private static final TenantId TENANT = TenantId.of("11111111-1111-4111-8111-111111111111");
    private static final Code ENTITY = new Code("customer");
    private static final Code APPLICATION = new Code("crm");
    private static final String TARGET = "crm.customer";

    private final MemoryDictionaries dictionaries = new MemoryDictionaries();
    private final MemoryEntities entities = new MemoryEntities(dictionaries);
    private final MemoryMaterializations materializations = new MemoryMaterializations();
    private final MemoryDdlScripts scripts = new MemoryDdlScripts();
    private final DialectRegistry dialectRegistry = new DialectRegistry(List.of(
            new PostgreSqlDialect(), new MySqlDialect(), new OracleDialect(),
            new TiDbDialect(), new OceanBaseDialect()));

    @Test
    void createAddDropAlterProducesThreeScriptsAndAnOrderedZip() throws Exception {
        MapUseCase useCase = useCase();
        entities.save(version("1.1.0", false));
        entities.save(version("1.2.0", true));
        entities.save(typedVersion("1.3.0"));

        MapUseCase.Result first = useCase.execute(command("1.1.0", false));
        useCase.execute(command("1.2.0", true));
        useCase.execute(command("1.3.0", true));

        List<DdlScript> history = scripts.findAll();
        assertThat(history).extracting(DdlScript::scriptVersion).containsExactly("V001", "V002", "V003");
        assertThat(history.get(0).script()).contains("CREATE TABLE", "model@sha256:");
        assertThat(history.get(1).script()).contains("ADD COLUMN", "DROP COLUMN");
        assertThat(history.get(2).script()).contains("ALTER COLUMN", "bigint");
        assertThat(history.get(2).fromVersion()).isEqualTo("1.2.0");
        assertThat(history.get(2).toVersion()).isEqualTo("1.3.0");
        assertThat(history.get(2).checksum()).isNotBlank();
        assertThat(materializations.findAll()).hasSize(1);
        assertThat(materializations.findAll().get(0).id().toString()).isEqualTo(first.materializationId());

        DomainException duplicate = catchThrowableOfType(() -> useCase.execute(command("1.3.0", true)),
                DomainException.class);
        assertThat(duplicate).isNotNull();
        assertThat(duplicate.errorCode()).isEqualTo(ErrorCode.TARGET_DUPLICATE);
        assertThat(scripts.findAll()).hasSize(3);

        RenderedExport zip = new DdlSqlHandler(dialectRegistry, GeneratorFixture.generator())
                .render(new ExportSource(ExportScope.tenant(), List.of(), List.of(), List.of(), List.of(),
                        List.of(), history), "POSTGRESQL");
        assertThat(zip.fileName()).isEqualTo("ddl-scripts.zip");
        Map<String, String> entries = unzip(zip.bytes());
        assertThat(entries.keySet()).containsExactly("crm/crm.customer/V001__create.sql",
                "crm/crm.customer/V002__alter.sql", "crm/crm.customer/V003__alter.sql", "README.txt");
        assertThat(entries.get("README.txt")).contains("crm/crm.customer/V001__create.sql",
                "{applicationCode}/{schema}.{table}/{scriptVersion}__{op}.sql");
        assertThat(entries.get("crm/crm.customer/V001__create.sql")).contains("CREATE TABLE");
    }

    @Test
    void baselineZipAddsV000AlongsideHistoryAndDefaultStaysIncremental() throws Exception {
        entities.save(version("1.1.0", false));
        useCase().execute(command("1.1.0", false, "POSTGRESQL",
                new TablePlacement(new Sharding(2, 2, ENTITY_FIELD), Partitioning.hash(ENTITY_FIELD, 4))));

        List<DdlScript> history = scripts.findAll();
        LogicalEntity entity = entities.find(ENTITY, SemVer.parse("1.1.0")).orElseThrow();
        ExportSource.TableArtifact artifact = new ExportSource.TableArtifact(materializations.findAll().get(0),
                entity, dictionaries.search("", Integer.MAX_VALUE));
        ExportSource source = new ExportSource(ExportScope.tenant(), List.of(), List.of(), List.of(), List.of(),
                List.of(artifact), history);
        DdlSqlHandler handler = new DdlSqlHandler(dialectRegistry, GeneratorFixture.generator());

        Map<String, String> withBaseline = unzip(handler.render(withBaseline(source), "POSTGRESQL").bytes());
        assertThat(withBaseline.keySet()).containsExactly("V000__baseline.sql",
                "crm/crm.customer/V001__create.sql", "README.txt");
        assertThat(withBaseline.get("V000__baseline.sql"))
                .contains("-- model@sha256:", "CREATE TABLE \"crm_0\".\"customer_0_0\"",
                        "CREATE TABLE \"crm_1\".\"customer_1_1\"", "PARTITION BY HASH", "FOR VALUES WITH");
        assertThat(withBaseline.get("README.txt"))
                .contains("执行策略（二选一）", "新环境：只执行 V000__baseline.sql",
                        "已有环境：只按 V001… 顺序执行增量脚本", "跳过 V000__baseline.sql",
                        "当前状态快照", "不是 V001 之前的历史版本");

        Map<String, String> without = unzip(handler.render(source, "POSTGRESQL").bytes());
        assertThat(without.keySet()).containsExactly("crm/crm.customer/V001__create.sql", "README.txt");
        assertThat(without).doesNotContainKey("V000__baseline.sql");
    }

    private static ExportSource withBaseline(ExportSource source) {
        return new ExportSource(source.scope(), source.applications(), source.dictionaries(), source.entities(),
                source.apiMaterializations(), source.tableArtifacts(), source.ddlScripts(), true);
    }

    @Test
    void mappingADifferentEntityToTheSameTargetIsRejected() {
        MapUseCase useCase = useCase();
        entities.save(version("1.1.0", false));
        LogicalEntity other = publish(new Code("other"), "1.1.0", List.of(
                LogicalField.dictionary(new Code("other.id"), "id", new Code("basic.uuid"), true,
                        null, null, null, true, Sensitivity.INTERNAL, "id",
                        dictionaryReferences(dictionaries.require(new Code("basic.uuid"))))), entities);
        entities.save(other);
        useCase.execute(command("1.1.0", false));

        MapUseCase.Command command = new MapUseCase.Command("other", "1.1.0", APPLICATION.value(),
                TargetKind.TABLE, TARGET, List.of(new MapUseCase.MappingCommand("other.id", "id", null, null,
                null, Masking.NONE, false)), List.of(), "POSTGRESQL");

        DomainException error = catchThrowableOfType(() -> useCase.execute(command), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.TARGET_DUPLICATE);
        assertThat(materializations.findAll()).hasSize(1);
    }

    @Test
    void anOlderVersionCannotDowngradeAnExistingTarget() {
        MapUseCase useCase = useCase();
        entities.save(version("1.1.0", false));
        entities.save(version("1.2.0", true));
        useCase.execute(command("1.2.0", true));

        DomainException error = catchThrowableOfType(() -> useCase.execute(command("1.1.0", false)),
                DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.TARGET_DUPLICATE);
        assertThat(scripts.findAll()).extracting(DdlScript::scriptVersion).containsExactly("V001");
    }

    @Test
    void replayingTheSameUpgradeDoesNotAppendAnotherScript() {
        MapUseCase useCase = useCase();
        LogicalEntity v1 = version("1.1.0", false);
        LogicalEntity v2 = version("1.2.0", true);
        entities.save(v1);
        entities.save(v2);
        useCase.execute(command("1.1.0", false));

        Materialization upgraded = Materialization.upgrade(UUID.randomUUID(), ENTITY, SemVer.parse("1.2.0"),
                APPLICATION, TargetKind.TABLE, TARGET, mapped("1.2.0", true), List.of(),
                (code, version) -> entities.find(code, version));
        DdlScriptUseCase use = scriptUseCase();
        DdlScript one = use.recordUpgrade(v1, materializations.findAll().get(0), v2, upgraded, "POSTGRESQL");
        DdlScript again = use.recordUpgrade(v1, materializations.findAll().get(0), v2, upgraded, "POSTGRESQL");

        assertThat(again.id()).isEqualTo(one.id());
        assertThat(scripts.findAll()).extracting(DdlScript::scriptVersion).containsExactly("V001", "V002");
    }

    @Test
    void addColumnSyntaxFollowsTheStoredDialect() {
        SqlDialect postgres = dialectRegistry.require("POSTGRESQL");
        SqlDialect mysql = dialectRegistry.require("MYSQL");
        SqlDialect oracle = dialectRegistry.require("ORACLE");

        assertThat(postgres.addColumn("\"crm\".\"customer\"", "nickname", "varchar(64)", true, "昵称"))
                .contains("ADD COLUMN \"nickname\" varchar(64)", "COMMENT ON COLUMN");
        assertThat(mysql.addColumn("`crm`.`customer`", "nickname", "varchar(64)", false, "昵称"))
                .contains("ADD COLUMN `nickname` varchar(64) NOT NULL COMMENT '昵称'");
        assertThat(oracle.addColumn("\"crm\".\"customer\"", "nickname", "varchar2(64)", true, "昵称"))
                .contains("ADD (\"nickname\" varchar2(64))", "COMMENT ON COLUMN");
        assertThat(dialectRegistry.require("TIDB").dropColumn("`crm`.`customer`", "nickname"))
                .contains("DROP COLUMN `nickname`");
        assertThat(dialectRegistry.require("OCEANBASE").dropColumn("`crm`.`customer`", "nickname"))
                .contains("DROP COLUMN `nickname`");
        assertThat(dialectRegistry.require("TIDB").addColumn("`crm`.`customer`", "nickname",
                "varchar(64)", true, "")).contains("ADD COLUMN `nickname`");
        assertThat(dialectRegistry.require("OCEANBASE").addColumn("`crm`.`customer`", "nickname",
                "varchar(64)", true, "")).contains("ADD COLUMN `nickname`");
        assertThat(catchThrowableOfType(() -> oracle.alterColumn("t", "c", "varchar2(8)", true, ""),
                ValidationFailedException.class)).isNotNull();
    }

    @Test
    void postgresRendersPrimaryKeyReplacementBeforeDroppingTheOldColumn() {
        PrimaryKeyChange change = primaryKeyChange();

        DdlScriptRenderer.Rendered rendered = renderer().renderAlter(change.from(), change.before(), change.to(),
                change.after(), "POSTGRESQL");

        String sql = rendered.script();
        assertThat(rendered.requiresReview()).isFalse();
        assertThat(sql).contains(
                "ALTER TABLE \"crm\".\"customer\" DROP CONSTRAINT IF EXISTS \"customer_pkey\";",
                "ALTER TABLE \"crm\".\"customer\" ADD COLUMN \"code\" varchar(64) NOT NULL",
                "ALTER TABLE \"crm\".\"customer\" DROP COLUMN \"id\";",
                "ALTER TABLE \"crm\".\"customer\" ADD PRIMARY KEY (\"code\");");
        assertThat(sql.indexOf("DROP CONSTRAINT")).isLessThan(sql.indexOf("ADD COLUMN"));
        assertThat(sql.indexOf("DROP COLUMN")).isLessThan(sql.indexOf("ADD PRIMARY KEY"));
    }

    @Test
    void mysqlRendersPrimaryKeyReplacementWithDropAndAddPrimaryKey() {
        PrimaryKeyChange change = primaryKeyChange();

        String sql = renderer().renderAlter(change.from(), change.before(), change.to(), change.after(), "MYSQL")
                .script();

        assertThat(sql).contains(
                "ALTER TABLE `crm`.`customer` DROP PRIMARY KEY;",
                "ALTER TABLE `crm`.`customer` ADD COLUMN `code` varchar(64) NOT NULL",
                "ALTER TABLE `crm`.`customer` DROP COLUMN `id`;",
                "ALTER TABLE `crm`.`customer` ADD PRIMARY KEY (`code`);");
        assertThat(sql.indexOf("DROP PRIMARY KEY")).isLessThan(sql.indexOf("ADD PRIMARY KEY"));
    }

    @Test
    void unsupportedDialectFallsBackToAPrimaryKeyReviewPlan() {
        PrimaryKeyChange change = primaryKeyChange();
        DdlScriptRendererImpl renderer = new DdlScriptRendererImpl(GeneratorFixture.generator(),
                new DialectRegistry(List.of(new FakeDialect())), dictionaries);

        DdlScriptRenderer.Rendered rendered = renderer.renderAlter(change.from(), change.before(), change.to(),
                change.after(), "FAKE");

        assertThat(rendered.requiresReview()).isTrue();
        assertThat(rendered.script()).contains("-- requires-review: 主键变化需人工迁移", "方言：FAKE",
                "旧主键：([id]) -> 新主键：([code])", "建议步骤");
    }

    @Test
    void shardedCreateRendersAllPhysicalTables() throws Exception {
        entities.save(version("1.1.0", false));

        useCase().execute(command("1.1.0", false, "POSTGRESQL", sharded(2, 2)));

        List<DdlScript> history = scripts.findAll();
        assertThat(history).hasSize(1);
        String sql = history.get(0).script();
        assertThat(count(sql, "CREATE TABLE")).isEqualTo(4);
        assertThat(sql).contains("\"crm_0\".\"customer_0_0\"", "\"crm_0\".\"customer_0_1\"",
                "\"crm_1\".\"customer_1_0\"", "\"crm_1\".\"customer_1_1\"");

        RenderedExport zip = new DdlSqlHandler(dialectRegistry, GeneratorFixture.generator())
                .render(new ExportSource(ExportScope.tenant(), List.of(), List.of(), List.of(), List.of(),
                        List.of(), history), "POSTGRESQL");
        assertThat(unzip(zip.bytes()).get("crm/crm.customer/V001__create.sql")).isEqualTo(sql);
    }

    @Test
    void mysqlMaterializationStoresItsDialectAndRendersMysqlSyntax() {
        entities.save(version("1.1.0", false));

        useCase().execute(command("1.1.0", false, "MYSQL", null));

        Materialization materialization = materializations.findAll().get(0);
        DdlScript script = scripts.findAll().get(0);
        assertThat(materialization.dialectCode()).isEqualTo("MYSQL");
        assertThat(script.dialectCode()).isEqualTo("MYSQL");
        assertThat(script.script()).contains("CREATE TABLE `crm`.`customer`", "`mobile`");
    }

    @Test
    void upgradeWithoutPlacementOrDialectInheritsTheExistingTarget() {
        entities.save(version("1.1.0", false));
        entities.save(version("1.2.0", false));
        MapUseCase useCase = useCase();

        useCase.execute(command("1.1.0", false, "MYSQL", sharded(2, 2)));
        useCase.execute(command("1.2.0", false, null, null));

        Materialization materialization = materializations.findAll().get(0);
        assertThat(materialization.placement()).isEqualTo(sharded(2, 2));
        assertThat(materialization.dialectCode()).isEqualTo("MYSQL");
        assertThat(scripts.findAll()).extracting(DdlScript::scriptVersion).containsExactly("V001", "V002");
        assertThat(scripts.findAll()).extracting(DdlScript::dialectCode).containsExactly("MYSQL", "MYSQL");
        assertThat(scripts.findAll().get(1).script())
                .doesNotContain("shrink_plan", "需人工迁移", "PARTITION BY");
    }

    @Test
    void tenantLevelZipUsesApplicationDirectoriesSoSameTableNamesDoNotCollide() throws Exception {
        Instant at = Instant.parse("2026-12-09T00:00:00Z");
        DdlScript crm = DdlScript.create(UUID.randomUUID(), TENANT, "crm", "crm.customer", "customer",
                null, "1.1.0", "V001", "CREATE: CREATE TABLE crm.customer", "MYSQL",
                "CREATE TABLE `crm`.`customer` (`id` varchar(36));", false, at);
        DdlScript oms = DdlScript.create(UUID.randomUUID(), TENANT, "oms", "oms.customer", "customer",
                null, "1.1.0", "V001", "CREATE: CREATE TABLE oms.customer", "MYSQL",
                "CREATE TABLE `oms`.`customer` (`id` varchar(36));", false, at);

        RenderedExport zip = new DdlSqlHandler(dialectRegistry, GeneratorFixture.generator())
                .render(new ExportSource(ExportScope.tenant(), List.of(), List.of(), List.of(), List.of(),
                        List.of(), List.of(crm, oms)), "MYSQL");

        Map<String, String> entries = unzip(zip.bytes());
        assertThat(entries.keySet()).containsExactly("crm/crm.customer/V001__create.sql",
                "oms/oms.customer/V001__create.sql", "README.txt");
        assertThat(entries.get("crm/crm.customer/V001__create.sql")).contains("`crm`.`customer`");
        assertThat(entries.get("oms/oms.customer/V001__create.sql")).contains("`oms`.`customer`");
    }

    @Test
    void mysqlAndPostgresHashPartitionsUseNativeSyntax() {
        LogicalEntity entity = version("1.1.0", false);
        Materialization target = restored(entity.version(), "1.1.0",
                new TablePlacement(null, Partitioning.hash(ENTITY_FIELD, 4)));
        DdlScriptRendererImpl renderer = new DdlScriptRendererImpl(GeneratorFixture.generator(), dialectRegistry,
                dictionaries);

        String mysql = renderer.renderCreate(entity, target, "MYSQL").script();
        String postgres = renderer.renderCreate(entity, target, "POSTGRESQL").script();

        assertThat(mysql).contains("PARTITION BY HASH(`id`) PARTITIONS 4");
        assertThat(postgres).contains("PARTITION BY HASH (\"id\")")
                .contains("FOR VALUES WITH (MODULUS 4, REMAINDER 0)",
                        "FOR VALUES WITH (MODULUS 4, REMAINDER 3)");
        assertThat(count(postgres, "CREATE TABLE")).isEqualTo(5);
    }

    @Test
    void increasingTableCountOnlyCreatesTheNewPhysicalTable() {
        entities.save(version("1.1.0", false));
        entities.save(version("1.2.0", false));
        MapUseCase useCase = useCase();

        useCase.execute(command("1.1.0", false, "POSTGRESQL", sharded(1, 2)));
        useCase.execute(command("1.2.0", false, "POSTGRESQL", sharded(1, 3)));

        List<DdlScript> history = scripts.findAll();
        assertThat(history).extracting(DdlScript::scriptVersion).containsExactly("V001", "V002");
        assertThat(history.get(1).script()).contains("\"crm_0\".\"customer_0_2\"")
                .doesNotContain("\"crm_0\".\"customer_0_0\"", "ALTER TABLE");
        assertThat(count(history.get(1).script(), "CREATE TABLE")).isEqualTo(1);
    }

    @Test
    void mysqlRebuildsHashPartitionsInPlaceWithABackupWarning() {
        LogicalEntity v1 = version("1.1.0", false);
        LogicalEntity v2 = version("1.2.0", false);
        Materialization before = restored(v1.version(), "1.1.0",
                new TablePlacement(null, Partitioning.hash(ENTITY_FIELD, 4)));
        Materialization after = restored(v2.version(), "1.2.0",
                new TablePlacement(null, Partitioning.hash(ENTITY_FIELD, 8)));

        DdlScriptRenderer.Rendered rendered = renderer().renderAlter(v1, before, v2, after, "MYSQL");

        assertThat(rendered.requiresReview()).isFalse();
        assertThat(rendered.script()).contains(
                "ALTER TABLE `crm`.`customer` PARTITION BY HASH(`id`) PARTITIONS 8;",
                "会重建分区", "停机窗口");
    }

    @Test
    void postgresHashPartitionChangeProducesAReviewPlanWithoutDangerousDdl() {
        LogicalEntity v1 = version("1.1.0", false);
        LogicalEntity v2 = version("1.2.0", false);
        Materialization before = restored(v1.version(), "1.1.0",
                new TablePlacement(null, Partitioning.hash(ENTITY_FIELD, 4)));
        Materialization after = restored(v2.version(), "1.2.0",
                new TablePlacement(null, Partitioning.hash(ENTITY_FIELD, 8)));

        DdlScriptRenderer.Rendered rendered = renderer().renderAlter(v1, before, v2, after, "POSTGRESQL");

        assertThat(rendered.requiresReview()).isTrue();
        assertThat(rendered.script()).contains("-- requires-review: HASH 分区数变化 4 -> 8",
                "不支持原地 HASH 重分区", "建议步骤", "PARTITIONS 8")
                .doesNotContain("ALTER TABLE");
    }

    @Test
    void shrinkingShardsProducesAReviewPlanWithCreateAndInsertSelect() {
        LogicalEntity v1 = version("1.1.0", false);
        LogicalEntity v2 = version("1.2.0", false);
        Materialization before = restored(v1.version(), "1.1.0", sharded(2, 2));
        Materialization after = restored(v2.version(), "1.2.0", sharded(1, 1));

        DdlScriptRenderer.Rendered rendered = renderer().renderAlter(v1, before, v2, after, "POSTGRESQL");

        assertThat(rendered.requiresReview()).isTrue();
        assertThat(rendered.script())
                .contains("-- shrink_plan: 分片缩减 2x2 -> 1x1",
                        "CREATE TABLE \"crm_0\".\"customer_0_0\"",
                        "INSERT INTO \"crm_0\".\"customer_0_0\" (\"id\", \"mobile\", \"legacy\")",
                        "SELECT \"id\", \"mobile\", \"legacy\" FROM \"crm_0\".\"customer_0_1\";",
                        "FROM \"crm_1\".\"customer_1_1\";",
                        "已是新布局的一部分，无需自复制", "双写", "DROP TABLE")
                .doesNotContain("ALTER TABLE");
        assertThat(count(rendered.script(), "INSERT INTO")).isEqualTo(3);
        assertThat(rendered.script()).doesNotContain(
                "SELECT \"id\", \"mobile\", \"legacy\" FROM \"crm_0\".\"customer_0_0\";");
    }

    @Test
    void requiresReviewPropagatesToTheStoredScriptAndExportReadme() throws Exception {
        LogicalEntity v1 = version("1.1.0", false);
        LogicalEntity v2 = version("1.2.0", false);
        Materialization before = restored(v1.version(), "1.1.0",
                new TablePlacement(null, Partitioning.hash(ENTITY_FIELD, 4)));
        Materialization after = restored(v2.version(), "1.2.0",
                new TablePlacement(null, Partitioning.hash(ENTITY_FIELD, 8)));

        DdlScript stored = scriptUseCase().recordUpgrade(v1, before, v2, after, "POSTGRESQL");

        assertThat(stored.requiresReview()).isTrue();
        assertThat(stored.description()).contains("需人工复核");
        RenderedExport zip = new DdlSqlHandler(dialectRegistry, GeneratorFixture.generator())
                .render(new ExportSource(ExportScope.tenant(), List.of(), List.of(), List.of(), List.of(),
                        List.of(), List.of(stored)), "POSTGRESQL");
        Map<String, String> entries = unzip(zip.bytes());
        assertThat(entries).containsKey("crm/crm.customer/V001__alter.sql");
        assertThat(entries.get("README.txt"))
                .contains("crm/crm.customer/V001__alter.sql", "[需人工复核]", "requiresReview");
        assertThat(entries.get("crm/crm.customer/V001__alter.sql"))
                .contains("-- requires-review: HASH 分区数变化");
    }

    @Test
    void unsupportedPlacementChangesRequireManualMigration() {
        LogicalEntity v1 = version("1.1.0", false);
        LogicalEntity v2 = version("1.2.0", false);
        DdlScriptRendererImpl renderer = renderer();
        Materialization before = restored(v1.version(), "1.1.0", sharded(2, 2));
        Materialization renamed = restored(v2.version(), "1.2.0",
                new TablePlacement(new Sharding(2, 2, ENTITY_FIELD, "t_{db}_{table}"), null));
        Materialization oracleRange = restored(v2.version(), "1.2.0",
                new TablePlacement(null, Partitioning.range(ENTITY_FIELD, "100", List.of("100"))));

        ValidationFailedException error = catchThrowableOfType(
                () -> renderer.renderAlter(v1, before, v2, renamed, "POSTGRESQL"),
                ValidationFailedException.class);
        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThat(error.getMessage()).contains("需人工迁移");
        assertThat(catchThrowableOfType(() -> renderer.renderCreate(v2, oracleRange, "ORACLE"),
                ValidationFailedException.class)).isNotNull();
    }

    @Test
    void addingARangeBoundaryUsesTheDialectNativeStatement() {
        LogicalEntity v1 = version("1.1.0", false);
        LogicalEntity v2 = version("1.2.0", false);
        Partitioning beforeRange = Partitioning.range(ENTITY_FIELD, "100", List.of("100"));
        Partitioning afterRange = Partitioning.range(ENTITY_FIELD, "100", List.of("100", "200"));
        Materialization before = restored(v1.version(), "1.1.0", new TablePlacement(null, beforeRange));
        Materialization after = restored(v2.version(), "1.2.0", new TablePlacement(null, afterRange));
        DdlScriptRendererImpl renderer = new DdlScriptRendererImpl(GeneratorFixture.generator(), dialectRegistry,
                dictionaries);

        String postgres = renderer.renderAlter(v1, before, v2, after, "POSTGRESQL").script();
        String mysql = renderer.renderAlter(v1, before, v2, after, "MYSQL").script();

        assertThat(postgres).contains("CREATE TABLE \"crm\".\"customer_p1\" PARTITION OF \"crm\".\"customer\"")
                .contains("FOR VALUES FROM (100) TO (200)");
        assertThat(mysql).contains("ALTER TABLE `crm`.`customer` ADD PARTITION")
                .contains("PARTITION customer_p1 VALUES LESS THAN (200)");
    }

    private static final Code ENTITY_FIELD = new Code("customer.id");

    private static int count(String text, String needle) {
        int total = 0;
        int index = text.indexOf(needle);
        while (index >= 0) {
            total++;
            index = text.indexOf(needle, index + needle.length());
        }
        return total;
    }

    private static TablePlacement sharded(int databases, int tables) {
        return new TablePlacement(new Sharding(databases, tables, ENTITY_FIELD), null);
    }

    private DdlScriptRendererImpl renderer() {
        return new DdlScriptRendererImpl(GeneratorFixture.generator(), dialectRegistry, dictionaries);
    }

    private PrimaryKeyChange primaryKeyChange() {
        LogicalEntity v1 = version("1.1.0", false);
        LogicalEntity v2 = codeIdentityVersion("1.2.0");
        List<FieldMapping> beforeMappings = List.of(
                FieldMapping.of(new Code("customer.id"), "id", null, null, null, Masking.NONE, false),
                FieldMapping.of(new Code("customer.mobile"), "mobile", 32, null, null, Masking.PARTIAL, false));
        List<FieldMapping> afterMappings = List.of(
                FieldMapping.of(new Code("customer.code"), "code", null, null, null, Masking.NONE, false),
                FieldMapping.of(new Code("customer.mobile"), "mobile", 32, null, null, Masking.PARTIAL, false));
        Materialization before = Materialization.restore(UUID.randomUUID(), ENTITY, SemVer.parse("1.1.0"),
                APPLICATION, TargetKind.TABLE, TARGET, beforeMappings, List.of());
        Materialization after = Materialization.restore(UUID.randomUUID(), ENTITY, SemVer.parse("1.2.0"),
                APPLICATION, TargetKind.TABLE, TARGET, afterMappings, List.of());
        return new PrimaryKeyChange(v1, before, v2, after);
    }

    private LogicalEntity codeIdentityVersion(String version) {
        DictionaryItem text = dictionaries.require(new Code("basic.text"));
        DictionaryItem mobile = dictionaries.require(new Code("phone.mobile"));
        List<LogicalField> fields = List.of(
                LogicalField.dictionary(new Code("customer.code"), "code", text.code(), true,
                        null, null, null, true, Sensitivity.PUBLIC, "code", dictionaryReferences(text)),
                LogicalField.dictionary(new Code("customer.mobile"), "mobile", mobile.code(), true,
                        32, null, null, false, Sensitivity.CONFIDENTIAL, "mobile",
                        dictionaryReferences(mobile)));
        return publish(ENTITY, version, fields, entities);
    }

    private record PrimaryKeyChange(LogicalEntity from, Materialization before, LogicalEntity to,
                                    Materialization after) {
    }

    private Materialization restored(SemVer entityVersion, String versionText, TablePlacement placement) {
        return Materialization.restore(UUID.randomUUID(), ENTITY, SemVer.parse(versionText), APPLICATION,
                TargetKind.TABLE, TARGET, mapped(versionText, false), List.of(), placement);
    }

    private MapUseCase useCase() {
        return new MapUseCase(entities, dictionaries, materializations, new MemoryArtifacts(),
                () -> TENANT, () -> UUID.randomUUID(),
                cn.org.openbanking.dcc.app.materialize.MaterializationHasher.DEFAULT, scriptUseCase());
    }

    private DdlScriptUseCase scriptUseCase() {
        DdlScriptRendererImpl renderer = new DdlScriptRendererImpl(GeneratorFixture.generator(), dialectRegistry,
                dictionaries);
        return new DdlScriptUseCase(scripts, renderer, () -> UUID.randomUUID(),
                Clock.fixed(Instant.parse("2026-12-09T00:00:00Z"), ZoneOffset.UTC), () -> TENANT);
    }

    private MapUseCase.Command command(String version, boolean nickname) {
        return command(version, nickname, "POSTGRESQL", null);
    }

    private MapUseCase.Command command(String version, boolean nickname, String dialectCode,
                                       TablePlacement placement) {
        return new MapUseCase.Command(ENTITY.value(), version, APPLICATION.value(), TargetKind.TABLE, TARGET,
                fields(version, nickname), List.of(), dialectCode, placement);
    }

    private static List<MapUseCase.MappingCommand> fields(String version, boolean nickname) {
        List<MapUseCase.MappingCommand> mappings = new ArrayList<>();
        mappings.add(new MapUseCase.MappingCommand("customer.id", "id", null, null, null, Masking.NONE, false));
        mappings.add(new MapUseCase.MappingCommand("customer.mobile", "mobile", 32, null, null,
                Masking.PARTIAL, false));
        if (!nickname) {
            mappings.add(new MapUseCase.MappingCommand("customer.legacy", "legacy", 16, null, null,
                    Masking.NONE, null));
        } else {
            mappings.add(new MapUseCase.MappingCommand("customer.nickname", "nickname",
                    "1.3.0".equals(version) ? null : 64, null, null, Masking.NONE, null));
        }
        return mappings;
    }

    private static List<FieldMapping> mapped(String version, boolean nickname) {
        return fields(version, nickname).stream()
                .map(command -> FieldMapping.of(new Code(command.fieldCode()), command.targetField(),
                        command.length(), command.precision(), command.scale(), command.masking(),
                        command.nullable()))
                .toList();
    }

    private LogicalEntity version(String version, boolean nickname) {
        List<LogicalField> fields = commonFields();
        if (nickname) {
            fields.add(field("customer.nickname", dictionaries.require(new Code("basic.text")), "nickname"));
        } else {
            fields.add(field("customer.legacy", dictionaries.require(new Code("basic.text")), "legacy"));
        }
        return publish(ENTITY, version, fields, entities);
    }

    private LogicalEntity typedVersion(String version) {
        List<LogicalField> fields = commonFields();
        fields.add(field("customer.nickname", dictionaries.require(new Code("basic.long")), "nickname"));
        return publish(ENTITY, version, fields, entities);
    }

    private List<LogicalField> commonFields() {
        DictionaryItem uuid = dictionaries.require(new Code("basic.uuid"));
        DictionaryItem mobile = dictionaries.require(new Code("phone.mobile"));
        return new ArrayList<>(List.of(
                LogicalField.dictionary(new Code("customer.id"), "id", uuid.code(), true, null, null, null, true,
                        Sensitivity.INTERNAL, "id", dictionaryReferences(uuid)),
                LogicalField.dictionary(new Code("customer.mobile"), "mobile", mobile.code(), true, 32, null, null,
                        false, Sensitivity.CONFIDENTIAL, "mobile", dictionaryReferences(mobile))));
    }

    private static LogicalField field(String code, DictionaryItem dictionary, String name) {
        return LogicalField.dictionary(new Code(code), name, dictionary.code(), false,
                null, null, null, false, dictionary.sensitivity(), name, dictionaryReferences(dictionary));
    }

    private static ModelReferences dictionaryReferences(DictionaryItem dictionary) {
        return new ModelReferences() {
            @Override
            public Optional<LifecycleStatus> conceptStatus(Code code) {
                return Optional.of(LifecycleStatus.ACTIVE);
            }

            @Override
            public Optional<DictionaryConstraint> dictionary(Code code) {
                return Optional.of(new DictionaryConstraint(dictionary.code(), dictionary.dataType(),
                        dictionary.required(), dictionary.length(), dictionary.precision(), dictionary.scale(),
                        dictionary.sensitivity(), dictionary.status()));
            }

            @Override
            public Optional<EntityView> entity(Code code) {
                return Optional.empty();
            }
        };
    }

    private static LogicalEntity publish(Code code, String version, List<LogicalField> fields,
                                         ModelReferences references) {
        return LogicalEntity.create(UUID.nameUUIDFromBytes((code + version).getBytes()), code, "客户实体",
                code, null, SemVer.parse(version), null, fields, references).publish();
    }

    private static Map<String, String> unzip(byte[] bytes) throws Exception {
        Map<String, String> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries.put(entry.getName(), new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        return entries;
    }

    private static final class MemoryDictionaries implements DictionaryRepository {

        private final Map<String, DictionaryItem> rows = new LinkedHashMap<>();

        MemoryDictionaries() {
            row("basic.uuid", DataType.UUID, null, true, Sensitivity.INTERNAL);
            row("phone.mobile", DataType.STRING, 32, true, Sensitivity.CONFIDENTIAL);
            row("basic.text", DataType.STRING, 64, false, Sensitivity.PUBLIC);
            row("basic.long", DataType.LONG, null, false, Sensitivity.PUBLIC);
        }

        private void row(String code, DataType type, Integer length, boolean required, Sensitivity sensitivity) {
            Code key = new Code(code);
            DictionaryItem item = DictionaryItem.create(UUID.nameUUIDFromBytes(code.getBytes()), key, code, type,
                    length, null, null, required, null, List.of(), sensitivity, this).activate();
            rows.put(code, item);
        }

        DictionaryItem require(Code code) {
            return findByCode(code).orElseThrow();
        }

        @Override
        public Optional<DictionaryItem> findByCode(Code code) {
            return Optional.ofNullable(rows.get(code.value()));
        }

        @Override
        public List<Reference> referencesOf(Code dictionaryCode) {
            return List.of();
        }

        @Override
        public DictionaryItem save(DictionaryItem item) {
            rows.put(item.code().value(), item);
            return item;
        }

        @Override
        public List<DictionaryItem> search(String query, int limit) {
            return List.copyOf(rows.values());
        }
    }

    private static final class MemoryEntities implements EntityRepository {

        private final Map<String, LogicalEntity> rows = new LinkedHashMap<>();
        private final DictionaryRepository dictionaries;

        MemoryEntities(DictionaryRepository dictionaries) {
            this.dictionaries = dictionaries;
        }

        @Override
        public LogicalEntity save(LogicalEntity entity) {
            rows.put(entity.code().value() + "@" + entity.version(), entity);
            return entity;
        }

        @Override
        public Optional<LogicalEntity> find(Code code, SemVer version) {
            return Optional.ofNullable(rows.get(code.value() + "@" + version));
        }

        @Override
        public Optional<LogicalEntity> findCurrent(Code code) {
            return rows.values().stream().filter(row -> row.code().equals(code)).findFirst();
        }

        @Override
        public List<LogicalEntity> versions(Code code) {
            return rows.values().stream().filter(row -> row.code().equals(code)).toList();
        }

        @Override
        public List<LogicalEntity> search(String query, int limit) {
            return List.copyOf(rows.values());
        }

        @Override
        public Optional<LifecycleStatus> conceptStatus(Code code) {
            return Optional.of(LifecycleStatus.ACTIVE);
        }

        @Override
        public Optional<DictionaryConstraint> dictionary(Code code) {
            return dictionaries.findByCode(code).map(item -> new DictionaryConstraint(item.code(), item.dataType(),
                    item.required(), item.length(), item.precision(), item.scale(), item.sensitivity(),
                    item.status()));
        }

        @Override
        public Optional<EntityView> entity(Code code) {
            return Optional.empty();
        }
    }

    private static final class MemoryArtifacts implements ArtifactStore {

        private final Map<UUID, Artifact> rows = new LinkedHashMap<>();

        @Override
        public Artifact save(Artifact artifact) {
            rows.put(artifact.id(), artifact);
            return artifact;
        }

        @Override
        public List<Artifact> findByApplication(Code applicationCode) {
            return List.copyOf(rows.values());
        }

        @Override
        public void deleteByMaterialization(UUID materializationId) {
            rows.values().removeIf(row -> row.materializationId().equals(materializationId));
        }
    }

    private static final class MemoryDdlScripts implements DdlScriptStore {

        private final Map<String, DdlScript> rows = new LinkedHashMap<>();

        @Override
        public DdlScript save(DdlScript script) {
            rows.putIfAbsent(key(script), script);
            return rows.get(key(script));
        }

        @Override
        public List<DdlScript> findByTarget(String applicationCode, String targetRef) {
            return rows.values().stream()
                    .filter(script -> script.applicationCode().equals(applicationCode))
                    .filter(script -> script.targetRef().equals(targetRef))
                    .sorted(Comparator.comparing(DdlScript::scriptVersion))
                    .toList();
        }

        @Override
        public List<DdlScript> findAll() {
            return rows.values().stream()
                    .sorted(Comparator.comparing(DdlScript::applicationCode)
                            .thenComparing(DdlScript::targetRef)
                            .thenComparing(DdlScript::scriptVersion))
                    .toList();
        }

        private static String key(DdlScript script) {
            return script.applicationCode() + "/" + script.targetRef() + "/" + script.entityCode() + "/"
                    + script.fromVersion() + "/" + script.toVersion();
        }
    }

    private static final class MemoryMaterializations implements MaterializationStore {

        private final Map<UUID, Materialization> rows = new LinkedHashMap<>();
        private final Map<String, UUID> targets = new LinkedHashMap<>();

        @Override
        public boolean exists(Code applicationCode, TargetKind targetKind, String targetName) {
            return targets.containsKey(key(applicationCode, targetKind, targetName));
        }

        @Override
        public Materialization save(Materialization materialization) {
            rows.put(materialization.id(), materialization);
            targets.put(key(materialization.applicationCode(), materialization.targetKind(),
                    materialization.targetName()), materialization.id());
            return materialization;
        }

        @Override
        public Materialization update(Materialization materialization) {
            return save(materialization);
        }

        @Override
        public Optional<Materialization> findByTarget(Code applicationCode, TargetKind targetKind,
                                                      String targetName) {
            UUID id = targets.get(key(applicationCode, targetKind, targetName));
            return id == null ? Optional.empty() : Optional.ofNullable(rows.get(id));
        }

        @Override
        public Optional<Materialization> findById(UUID id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public List<Materialization> findByApplication(Code applicationCode) {
            return rows.values().stream().filter(row -> row.applicationCode().equals(applicationCode)).toList();
        }

        @Override
        public List<Materialization> findAll() {
            return List.copyOf(rows.values());
        }

        private static String key(Code application, TargetKind kind, String name) {
            return application.value() + "/" + kind + "/" + name;
        }
    }
}
