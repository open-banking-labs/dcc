package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.app.ddl.DdlScriptRenderer;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.Partitioning;
import cn.org.openbanking.dcc.domain.materialize.Sharding;
import cn.org.openbanking.dcc.domain.materialize.TablePlacement;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.DictionaryConstraint;
import cn.org.openbanking.dcc.domain.model.EntityView;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.model.ModelReferences;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.generator.ArtifactFormatRegistry;
import cn.org.openbanking.dcc.generator.ArtifactGenerator;
import cn.org.openbanking.dcc.generator.DdlFormatHandler;
import cn.org.openbanking.dcc.generator.DdlScriptRendererImpl;
import cn.org.openbanking.dcc.generator.TemplateRenderer;
import cn.org.openbanking.dcc.generator.dialect.PostgreSqlDialect;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationInfoService;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the real PostgreSQL migrations and generated PostgreSQL DDL against a live server.
 * The test is skipped unless {@code DCC_TEST_PG_URL} points at a disposable database.
 */
class PostgresMigrationSmokeTest {

    private static final String URL = env("DCC_TEST_PG_URL");
    private static final String USER = env("DCC_TEST_PG_USER");
    private static final String PASSWORD = env("DCC_TEST_PG_PASSWORD");
    private static final String MIGRATIONS = "classpath:db/migration";

    private static final Code ENTITY = new Code("customer");
    private static final DialectRegistry DIALECTS = new DialectRegistry(List.of(new PostgreSqlDialect()));

    @BeforeEach
    void requirePostgresEnvironment() {
        Assumptions.assumeTrue(!URL.isBlank(),
                "DCC_TEST_PG_URL is not set; skipping the PostgreSQL smoke test");
        Assumptions.assumeTrue(!USER.isBlank(),
                "DCC_TEST_PG_USER is not set; skipping the PostgreSQL smoke test");
    }

    @Test
    void flywayMigrationReachesLatestVersionAndCreatesReviewColumns() throws Exception {
        String schema = uniqueName("dcc_pg_mig");
        try (Connection connection = connect()) {
            execute(connection, "create schema if not exists " + quote(schema));
            Flyway flyway = Flyway.configure()
                    .dataSource(URL, USER, PASSWORD)
                    .locations(MIGRATIONS)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .cleanDisabled(false)
                    .load();
            flyway.clean();
            var migration = flyway.migrate();

            MigrationInfoService info = flyway.info();
            MigrationInfo current = info.current();
            assertThat(current).isNotNull();
            assertThat(current.getState()).isEqualTo(MigrationState.SUCCESS);
            assertThat(info.pending()).isEmpty();
            assertThat(migration.migrationsExecuted).isGreaterThanOrEqualTo(12);
            assertThat(info.applied()).hasSizeGreaterThanOrEqualTo(12);
            assertThat(count(connection, "select count(*) from " + quote(schema)
                    + ".flyway_schema_history where success")).isGreaterThanOrEqualTo(12);

            assertThat(columnsOf(connection, schema, "materialization")).contains("row_version");
            assertThat(columnsOf(connection, schema, "ddl_script")).contains("requires_review");
            assertThat(columnsOf(connection, schema, "export_job")).contains("started_at");
            assertThat(tablesOf(connection, schema)).contains(
                    "tenant", "concept", "logical_entity", "materialization", "artifact",
                    "change_request", "ddl_script", "export_job", "quality_rule", "audit_entry");
            assertThat(uniqueColumnsOf(connection, schema, "artifact", "ux_artifact_materialization"))
                    .containsExactly("materialization_id");
        } finally {
            dropSchema(schema);
        }
    }

    @Test
    void generatedPostgresDdlCreatesShardedPartitionsAndAlterChangesColumns() throws Exception {
        String application = uniqueName("pgddl");
        Code appCode = new Code(application);
        SemVer v1 = SemVer.parse("1.0.0");
        SemVer v2 = SemVer.parse("1.1.0");
        LogicalEntity before = entity(v1, false);
        LogicalEntity after = entity(v2, true);
        TablePlacement placement = new TablePlacement(
                new Sharding(2, 2, new Code("customer.id")), Partitioning.hash(new Code("customer.id"), 4));
        Materialization baseline = materialization(appCode, "customer", v1, false, placement);

        List<String> schemas = placement.physicalTables(appCode, "customer").stream()
                .map(table -> table.schema()).distinct().toList();
        assertThat(schemas).containsExactly(application + "_0", application + "_1");
        try (Connection connection = connect()) {
            for (String schema : schemas) {
                execute(connection, "create schema if not exists " + quote(schema));
            }

            DdlScriptRenderer renderer = renderer();
            DdlScriptRenderer.Rendered create = renderer.renderCreate(before, baseline, "POSTGRESQL");
            assertThat(create.requiresReview()).isFalse();
            assertThat(create.script()).contains("PARTITION BY HASH", "PARTITION OF");
            executeScript(connection, create.script());

            String schemaList = placeholders(schemas.size());
            Object[] schemaArgs = schemas.toArray();
            assertThat(count(connection, "select count(*) from pg_class c "
                    + "join pg_namespace n on n.oid = c.relnamespace "
                    + "where n.nspname in (" + schemaList + ") and c.relkind = 'p'", schemaArgs))
                    .isEqualTo(4);
            assertThat(count(connection, "select count(*) from pg_class c "
                    + "join pg_namespace n on n.oid = c.relnamespace "
                    + "where n.nspname in (" + schemaList + ") and c.relkind = 'r' and c.relispartition",
                    schemaArgs))
                    .isEqualTo(16);
            assertThat(strings(connection, "select c.relname from pg_class c "
                    + "join pg_namespace n on n.oid = c.relnamespace "
                    + "where n.nspname in (" + schemaList + ") and c.relkind = 'p' order by c.relname",
                    schemaArgs))
                    .containsExactly("customer_0_0", "customer_0_1", "customer_1_0", "customer_1_1");

            String parent = schemas.get(0) + ".customer_0_0";
            Materialization previous = materialization(appCode, parent, v1, false, null);
            Materialization next = materialization(appCode, parent, v2, true, null);
            DdlScriptRenderer.Rendered alter = renderer.renderAlter(before, previous, after, next, "POSTGRESQL");
            assertThat(alter.requiresReview()).isFalse();
            assertThat(alter.script()).contains("ADD COLUMN \"nickname\"", "ALTER COLUMN \"mobile\"",
                    "varchar(64)");
            executeScript(connection, alter.script());

            Map<String, Integer> parentColumns = columnLengths(connection, schemas.get(0), "customer_0_0");
            assertThat(parentColumns).containsEntry("nickname", 64).containsEntry("mobile", 64);
            Map<String, Integer> partitionColumns = columnLengths(connection, schemas.get(0), "customer_0_0_p0");
            assertThat(partitionColumns).containsEntry("nickname", 64).containsEntry("mobile", 64);
        } finally {
            for (String schema : schemas) {
                dropSchema(schema);
            }
        }
    }

    private static DdlScriptRenderer renderer() {
        TemplateRenderer templates = new TemplateRenderer();
        DdlFormatHandler ddl = new DdlFormatHandler(templates);
        ArtifactGenerator generator = new ArtifactGenerator(
                new ArtifactFormatRegistry(List.of(ddl)), DIALECTS, List.of(ddl));
        return new DdlScriptRendererImpl(generator, DIALECTS, NoDictionaries.INSTANCE);
    }

    private static LogicalEntity entity(SemVer version, boolean extended) {
        List<LogicalField> fields = new ArrayList<>();
        fields.add(field("customer.id", "id", DataType.UUID, true, null, null, null, true,
                Sensitivity.INTERNAL));
        fields.add(field("customer.mobile", "mobile", DataType.STRING, true, extended ? 64 : 32, null, null,
                false, Sensitivity.CONFIDENTIAL));
        fields.add(field("customer.amount", "amount", DataType.DECIMAL, false, null, 18, 2, false,
                Sensitivity.INTERNAL));
        if (extended) {
            fields.add(field("customer.nickname", "nickname", DataType.STRING, false, 64, null, null, false,
                    Sensitivity.PUBLIC));
        }
        return LogicalEntity.create(UUID.nameUUIDFromBytes((ENTITY.value() + version).getBytes(
                        StandardCharsets.UTF_8)), ENTITY, "Customer", ENTITY, null, version, null, fields,
                Model.INSTANCE).publish();
    }

    private static LogicalField field(String code, String name, DataType type, boolean required, Integer length,
                                      Integer precision, Integer scale, boolean identity,
                                      Sensitivity sensitivity) {
        return LogicalField.restore(new Code(code), name, null, type, required, length, precision, scale,
                name, identity, sensitivity, name);
    }

    private static List<FieldMapping> mappings(boolean extended) {
        List<FieldMapping> mappings = new ArrayList<>();
        mappings.add(FieldMapping.of(new Code("customer.id"), "id", null, null, null, Masking.NONE, false));
        mappings.add(FieldMapping.of(new Code("customer.mobile"), "mobile", extended ? 64 : 32, null, null,
                Masking.PARTIAL, false));
        mappings.add(FieldMapping.of(new Code("customer.amount"), "total_amount", null, 18, 2, Masking.NONE,
                null));
        if (extended) {
            mappings.add(FieldMapping.of(new Code("customer.nickname"), "nickname", null, null, null,
                    Masking.NONE, true));
        }
        return mappings;
    }

    private static Materialization materialization(Code application, String target, SemVer version,
                                                   boolean extended, TablePlacement placement) {
        return Materialization.restore(UUID.randomUUID(), ENTITY, version, application, TargetKind.TABLE, target,
                mappings(extended), List.of(), placement);
    }

    private static void executeScript(Connection connection, String script) throws SQLException {
        ScriptUtils.executeSqlScript(connection, new ByteArrayResource(script.getBytes(StandardCharsets.UTF_8)));
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static long count(Connection connection, String sql, Object... arguments) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, arguments);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }

    private static List<String> strings(Connection connection, String sql, Object... arguments)
            throws SQLException {
        List<String> values = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, arguments);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    values.add(result.getString(1));
                }
            }
        }
        return values;
    }

    private static List<String> tablesOf(Connection connection, String schema) throws SQLException {
        return strings(connection, "select table_name from information_schema.tables "
                + "where table_schema = ? and table_type = 'BASE TABLE' order by table_name", schema);
    }

    private static List<String> columnsOf(Connection connection, String schema, String table)
            throws SQLException {
        return strings(connection, "select column_name from information_schema.columns "
                + "where table_schema = ? and table_name = ? order by ordinal_position", schema, table);
    }

    private static List<String> uniqueColumnsOf(Connection connection, String schema, String table,
                                                String constraint) throws SQLException {
        return strings(connection, "select kcu.column_name from information_schema.table_constraints tc "
                + "join information_schema.key_column_usage kcu "
                + "on kcu.constraint_schema = tc.constraint_schema "
                + "and kcu.constraint_name = tc.constraint_name and kcu.table_name = tc.table_name "
                + "where tc.table_schema = ? and tc.table_name = ? and tc.constraint_type = 'UNIQUE' "
                + "and tc.constraint_name = ? order by kcu.ordinal_position",
                schema, table, constraint);
    }

    private static Map<String, Integer> columnLengths(Connection connection, String schema, String table)
            throws SQLException {
        Map<String, Integer> lengths = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "select column_name, character_maximum_length from information_schema.columns "
                        + "where table_schema = ? and table_name = ?")) {
            statement.setString(1, schema);
            statement.setString(2, table);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    lengths.put(result.getString(1), result.getObject(2, Integer.class));
                }
            }
        }
        return lengths;
    }

    private static void bind(PreparedStatement statement, Object... arguments) throws SQLException {
        for (int index = 0; index < arguments.length; index++) {
            statement.setObject(index + 1, arguments[index]);
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    private static void dropSchema(String schema) {
        try (Connection connection = connect()) {
            execute(connection, "drop schema if exists " + quote(schema) + " cascade");
        } catch (SQLException ignored) {
            // Best-effort cleanup: the original failure is more useful than a cleanup failure.
        }
    }

    private static String quote(String identifier) {
        return '"' + identifier.replace("\"", "\"\"") + '"';
    }

    private static String placeholders(int count) {
        return String.join(", ", java.util.Collections.nCopies(count, "?"));
    }

    private static String uniqueName(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private static String env(String name) {
        String value = System.getenv(name);
        return value == null ? "" : value.trim();
    }

    private static final class NoDictionaries implements DictionaryRepository {

        private static final NoDictionaries INSTANCE = new NoDictionaries();

        @Override
        public Optional<DictionaryItem> findByCode(Code code) {
            return Optional.empty();
        }

        @Override
        public List<Reference> referencesOf(Code dictionaryCode) {
            return List.of();
        }

        @Override
        public DictionaryItem save(DictionaryItem item) {
            throw new UnsupportedOperationException("read-only test dictionary repository");
        }

        @Override
        public List<DictionaryItem> search(String query, int limit) {
            return List.of();
        }
    }

    private static final class Model implements ModelReferences {

        private static final Model INSTANCE = new Model();

        @Override
        public Optional<LifecycleStatus> conceptStatus(Code conceptCode) {
            return Optional.of(LifecycleStatus.ACTIVE);
        }

        @Override
        public Optional<DictionaryConstraint> dictionary(Code dictionaryCode) {
            return Optional.empty();
        }

        @Override
        public Optional<EntityView> entity(Code entityCode) {
            return Optional.empty();
        }
    }
}
