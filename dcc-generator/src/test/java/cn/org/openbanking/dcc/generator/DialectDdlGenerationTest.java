package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.generator.dialect.MySqlDialect;
import cn.org.openbanking.dcc.generator.dialect.OceanBaseDialect;
import cn.org.openbanking.dcc.generator.dialect.OracleDialect;
import cn.org.openbanking.dcc.generator.dialect.PostgreSqlDialect;
import cn.org.openbanking.dcc.generator.dialect.TiDbDialect;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** ADR-0011: all five built-in dialects render the same mapping through their own conventions. */
class DialectDdlGenerationTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final ArtifactGenerator generator = GeneratorFixture.generator();

    @Test
    void postgresqlKeepsTheExistingGoldenDdl() {
        String ddl = generator.generateDdl(fixture.input("customer"), new PostgreSqlDialect()).content();

        assertThat(ddl).contains("CREATE TABLE \"crm\".\"customer\" (")
                .contains("  \"id\" uuid NOT NULL,\n"
                        + "  \"mobile\" varchar(32) NOT NULL,\n"
                        + "  \"total_amount\" numeric(18,2),\n"
                        + "  \"label\" varchar(16),\n"
                        + "  PRIMARY KEY (\"id\")\n")
                .endsWith(");\n")
                .doesNotContain("ENGINE=");
        assertThat(generator.generate(fixture.input("customer"), Format.DDL).content()).isEqualTo(ddl);
    }

    @Test
    void mysqlUsesBackticksDecimalChar36JsonAndTableOptions() {
        String ddl = generator.generateDdl(fixture.input("customer"), new MySqlDialect()).content();

        assertThat(ddl).contains("CREATE TABLE `crm`.`customer` (")
                .contains("  `id` char(36) NOT NULL,", "  `mobile` varchar(32) NOT NULL,",
                        "  `total_amount` decimal(18,2),", "  PRIMARY KEY (`id`)")
                .contains(") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;")
                .doesNotContain("\"crm\"");
    }

    @Test
    void oracleUsesVarchar2NumberAndChar36() {
        String ddl = generator.generateDdl(fixture.input("customer"), new OracleDialect()).content();

        assertThat(ddl).contains("CREATE TABLE \"crm\".\"customer\" (")
                .contains("  \"id\" char(36) NOT NULL,", "  \"mobile\" varchar2(32) NOT NULL,",
                        "  \"total_amount\" number(18,2),", "  PRIMARY KEY (\"id\")")
                .endsWith(");\n")
                .doesNotContain("ENGINE=");
    }

    @Test
    void tidbAndOceanbaseInheritMysqlRenderingButKeepTheirOwnCodes() {
        String tidb = generator.generateDdl(fixture.input("customer"), new TiDbDialect()).content();
        String oceanbase = generator.generateDdl(fixture.input("customer"), new OceanBaseDialect()).content();

        assertThat(tidb).isEqualTo(oceanbase)
                .isEqualTo(generator.generateDdl(fixture.input("customer"), new MySqlDialect()).content());
        assertThat(new TiDbDialect().code()).isEqualTo("TIDB");
        assertThat(new OceanBaseDialect().code()).isEqualTo("OCEANBASE");
        assertThat(new TiDbDialect().displayName()).isEqualTo("TiDB");
        assertThat(new OceanBaseDialect().displayName()).isEqualTo("OceanBase");
    }

    @Test
    void dialectColumnTypesCoverEveryLogicalDataType() {
        var postgres = new PostgreSqlDialect();
        var mysql = new MySqlDialect();
        var oracle = new OracleDialect();

        assertThat(postgres.columnType(DataType.JSON, null, null, null)).isEqualTo("jsonb");
        assertThat(postgres.columnType(DataType.BOOLEAN, null, null, null)).isEqualTo("boolean");
        assertThat(mysql.columnType(DataType.JSON, null, null, null)).isEqualTo("json");
        assertThat(mysql.columnType(DataType.BOOLEAN, null, null, null)).isEqualTo("tinyint(1)");
        assertThat(oracle.columnType(DataType.JSON, null, null, null)).isEqualTo("clob");
        assertThat(oracle.columnType(DataType.BOOLEAN, null, null, null)).isEqualTo("number(1)");
        assertThat(oracle.columnType(DataType.DATETIME, null, null, null)).isEqualTo("timestamp");
        assertThat(oracle.columnType(DataType.DATE, null, null, null)).isEqualTo("date");
        assertThat(oracle.columnType(DataType.DECIMAL, null, 18, 2)).isEqualTo("number(18,2)");
    }

    @Test
    void quoteEscapesEmbeddedQuoteCharacters() {
        assertThat(new PostgreSqlDialect().quote("we\"ird")).isEqualTo("\"we\"\"ird\"");
        assertThat(new MySqlDialect().quote("we`ird")).isEqualTo("`we``ird`");
        assertThat(new OracleDialect().quote("we\"ird")).isEqualTo("\"we\"\"ird\"");
    }
}
