package cn.org.openbanking.dcc.generator;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** T-03 · S-01/S-02/S-06: CREATE TABLE, header, column order, NOT NULL and identity key. */
class DdlGenerationTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final ArtifactGenerator generator = GeneratorFixture.generator();

    @Test
    void createsQualifiedTableWithModelHeader() {
        GeneratedFile file = generator.generate(fixture.input("customer"), Format.DDL);

        assertThat(file.name()).isEqualTo("customer.sql");
        assertThat(file.mediaType()).isEqualTo("text/x-sql");
        assertThat(file.content().lines().findFirst())
                .contains("-- generated from model@sha256:" + fixture.entity.contentHash());
        assertThat(file.content()).contains("CREATE TABLE \"crm\".\"customer\" (");
    }

    @Test
    void keepsEntityFieldOrderAndNullability() {
        String ddl = generator.generate(fixture.input("customer"), Format.DDL).content();

        assertThat(ddl).contains("  \"id\" uuid NOT NULL,\n"
                + "  \"mobile\" varchar(32) NOT NULL,\n"
                + "  \"total_amount\" numeric(18,2),\n"
                + "  \"label\" varchar(16),\n"
                + "  PRIMARY KEY (\"id\")\n");
        assertThat(ddl).contains("PRIMARY KEY (\"id\")");
    }

    @Test
    void acceptsSchemaQualifiedTargetName() {
        String ddl = generator.generate(fixture.input("sales.customer"), Format.DDL).content();

        assertThat(ddl).contains("CREATE TABLE \"sales\".\"customer\" (");
    }

    @Test
    void sha256CoversRenderedContent() {
        GeneratedFile file = generator.generate(fixture.input("customer"), Format.DDL);

        assertThat(file.sha256()).isEqualTo(cn.org.openbanking.dcc.domain.shared.ContentHash.sha256(file.content()));
        assertThat(file.sha256()).matches("[0-9a-f]{64}");
    }
}
