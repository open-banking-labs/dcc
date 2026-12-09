package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.drift.DatabaseDriftUseCase;
import cn.org.openbanking.dcc.app.drift.DatabaseDriftUseCase.Finding;
import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import cn.org.openbanking.dcc.app.support.AppFixture;
import cn.org.openbanking.dcc.domain.artifact.TargetSchema;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseDriftUseCaseTest {

    private final AppFixture fixture = new AppFixture();

    @Test
    void missingTableIsReportedAsError() {
        map();
        DatabaseDriftUseCase useCase = useCase(new FakeTargetSchema(Map.of()));

        List<Finding> findings = useCase.execute(command()).findings();

        assertThat(findings).hasSize(1);
        Finding finding = findings.get(0);
        assertThat(finding.kind()).isEqualTo(DatabaseDriftUseCase.MISSING_TABLE);
        assertThat(finding.ref()).isEqualTo("crm.customer");
        assertThat(finding.column()).isNull();
        assertThat(finding.severity()).isEqualTo("ERROR");
        assertThat(finding.message()).contains("public.customer");
    }

    @Test
    void missingColumnIsReportedAsError() {
        map();
        DatabaseDriftUseCase useCase = useCase(new FakeTargetSchema(
                Map.of("public.customer", Set.of("id"))));

        List<Finding> findings = useCase.execute(command()).findings();

        assertThat(findings).hasSize(1);
        Finding finding = findings.get(0);
        assertThat(finding.kind()).isEqualTo(DatabaseDriftUseCase.MISSING_COLUMN);
        assertThat(finding.ref()).isEqualTo("crm.customer");
        assertThat(finding.column()).isEqualTo("mobile");
        assertThat(finding.severity()).isEqualTo("ERROR");
        assertThat(finding.message()).contains("mobile");
    }

    @Test
    void extraColumnIsReportedAsWarning() {
        map();
        DatabaseDriftUseCase useCase = useCase(new FakeTargetSchema(
                Map.of("public.customer", Set.of("id", "mobile", "legacy"))));

        List<Finding> findings = useCase.execute(command()).findings();

        assertThat(findings).hasSize(1);
        Finding finding = findings.get(0);
        assertThat(finding.kind()).isEqualTo(DatabaseDriftUseCase.EXTRA_COLUMN);
        assertThat(finding.ref()).isEqualTo("crm.customer");
        assertThat(finding.column()).isEqualTo("legacy");
        assertThat(finding.severity()).isEqualTo("WARN");
        assertThat(finding.message()).contains("legacy");
    }

    @Test
    void defaultSchemaCanBeOverridden() {
        map();
        DatabaseDriftUseCase useCase = new DatabaseDriftUseCase(fixture.artifacts, fixture.materializations,
                Optional.of(new FakeTargetSchema(Map.of("crm.customer", Set.of("id", "mobile")))), "crm");

        assertThat(useCase.execute(command()).findings()).isEmpty();
    }

    @Test
    void noTargetSchemaIsRejected() {
        map();
        DatabaseDriftUseCase useCase = new DatabaseDriftUseCase(fixture.artifacts, fixture.materializations,
                Optional.empty());

        assertThatThrownBy(() -> useCase.execute(command()))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("dcc.drift.target.url");
    }

    private DatabaseDriftUseCase.Command command() {
        return new DatabaseDriftUseCase.Command("crm");
    }

    private DatabaseDriftUseCase useCase(TargetSchema target) {
        return new DatabaseDriftUseCase(fixture.artifacts, fixture.materializations, Optional.of(target));
    }

    private MapUseCase.Result map() {
        return new MapUseCase(fixture.entities, fixture.dictionaries, fixture.materializations,
                fixture.artifacts, fixture.tenants).execute(new MapUseCase.Command("customer", "1.1.0", "crm",
                        TargetKind.TABLE, "customer",
                        List.of(new MapUseCase.MappingCommand("customer.id", "id", null, null, null,
                                        Masking.NONE, false),
                                new MapUseCase.MappingCommand("customer.mobile", "mobile", 32, null, null,
                                        Masking.PARTIAL, false)),
                        List.of()));
    }

    private static final class FakeTargetSchema implements TargetSchema {

        private final Map<String, Set<String>> tables;

        private FakeTargetSchema(Map<String, Set<String>> tables) {
            this.tables = tables;
        }

        @Override
        public boolean tableExists(String schema, String table) {
            return tables.containsKey(schema + "." + table);
        }

        @Override
        public Set<String> columns(String schema, String table) {
            return tables.getOrDefault(schema + "." + table, Set.of());
        }
    }
}
