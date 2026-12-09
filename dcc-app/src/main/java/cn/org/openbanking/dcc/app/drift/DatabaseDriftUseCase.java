package cn.org.openbanking.dcc.app.drift;

import cn.org.openbanking.dcc.domain.artifact.Artifact;
import cn.org.openbanking.dcc.domain.artifact.ArtifactStore;
import cn.org.openbanking.dcc.domain.artifact.TargetSchema;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Read-only drift check against the real target database: table and column names only. */
public class DatabaseDriftUseCase {

    public static final String MISSING_TABLE = "MISSING_TABLE";
    public static final String MISSING_COLUMN = "MISSING_COLUMN";
    public static final String EXTRA_COLUMN = "EXTRA_COLUMN";
    private static final String ERROR = "ERROR";
    private static final String WARN = "WARN";
    private static final String DEFAULT_SCHEMA = "public";

    public record Command(String applicationCode) {
    }

    public record Finding(String kind, String ref, String column, String severity, String message) {
    }

    public record Result(List<Finding> findings) {
    }

    private final ArtifactStore artifacts;
    private final MaterializationStore materializations;
    private final Optional<TargetSchema> target;
    private final String schemaName;

    public DatabaseDriftUseCase(ArtifactStore artifacts, MaterializationStore materializations,
                                Optional<TargetSchema> target) {
        this(artifacts, materializations, target, DEFAULT_SCHEMA);
    }

    public DatabaseDriftUseCase(ArtifactStore artifacts, MaterializationStore materializations,
                                Optional<TargetSchema> target, String defaultSchema) {
        this.artifacts = Objects.requireNonNull(artifacts, "artifacts");
        this.materializations = Objects.requireNonNull(materializations, "materializations");
        this.target = Objects.requireNonNull(target, "target");
        this.schemaName = defaultSchema == null || defaultSchema.isBlank()
                ? DEFAULT_SCHEMA : defaultSchema.trim();
    }

    @Transactional(readOnly = true)
    public Result execute(Command command) {
        TargetSchema schema = target.orElseThrow(() -> new ValidationFailedException(
                "TargetSchema is not configured; set dcc.drift.target.url", "dcc.drift.target.url"));
        if (command == null || command.applicationCode() == null || command.applicationCode().isBlank()) {
            throw new ValidationFailedException("applicationCode is required", "applicationCode");
        }
        Code application = new Code(command.applicationCode().trim());
        List<Finding> findings = new ArrayList<>();
        for (Artifact artifact : artifacts.findByApplication(application)) {
            if (artifact.kind() != TargetKind.TABLE) {
                continue;
            }
            Materialization materialization = materializations.findById(artifact.materializationId()).orElse(null);
            if (materialization == null) {
                continue;
            }
            checkArtifact(artifact, materialization, schema, findings);
        }
        return new Result(List.copyOf(findings));
    }

    private void checkArtifact(Artifact artifact, Materialization materialization, TargetSchema schema,
                               List<Finding> findings) {
        String ref = artifact.ref();
        String table = materialization.targetName();
        if (table.isBlank()) {
            return;
        }
        if (!schema.tableExists(schemaName, table)) {
            findings.add(new Finding(MISSING_TABLE, ref, null, ERROR,
                    "Target table is missing: " + schemaName + "." + table));
            return;
        }

        Set<String> expected = materialization.fieldMappings().stream()
                .map(FieldMapping::targetField)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> actual = schema.columns(schemaName, table);
        for (String column : expected) {
            if (!contains(actual, column)) {
                findings.add(new Finding(MISSING_COLUMN, ref, column, ERROR,
                        "Target column is missing: " + column));
            }
        }
        for (String column : actual) {
            if (!contains(expected, column)) {
                findings.add(new Finding(EXTRA_COLUMN, ref, column, WARN,
                        "Target column is not mapped: " + column));
            }
        }
    }

    private static boolean contains(Set<String> names, String candidate) {
        return names.stream().anyMatch(name -> name.equalsIgnoreCase(candidate));
    }
}
