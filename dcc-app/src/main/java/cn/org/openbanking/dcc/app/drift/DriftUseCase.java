package cn.org.openbanking.dcc.app.drift;

import cn.org.openbanking.dcc.app.materialize.MaterializationHasher;
import cn.org.openbanking.dcc.domain.artifact.Artifact;
import cn.org.openbanking.dcc.domain.artifact.ArtifactStore;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/** Read-only metadata-side drift check: version lag, missing carrier, tampered hash. */
public class DriftUseCase {

    public static final String OUTDATED_VERSION = "OUTDATED_VERSION";
    public static final String MISSING_ARTIFACT = "MISSING_ARTIFACT";
    public static final String HASH_MISMATCH = "HASH_MISMATCH";
    private static final String ERROR = "ERROR";

    public record Command(String applicationCode) {
    }

    public record Finding(String kind, String ref, String severity, String expected, String actual) {
    }

    public record Result(List<Finding> findings) {
    }

    private final EntityRepository entities;
    private final MaterializationStore materializations;
    private final ArtifactStore artifacts;
    private final MaterializationHasher hashes;

    public DriftUseCase(EntityRepository entities, MaterializationStore materializations, ArtifactStore artifacts) {
        this(entities, materializations, artifacts, MaterializationHasher.DEFAULT);
    }

    public DriftUseCase(EntityRepository entities, MaterializationStore materializations, ArtifactStore artifacts,
                        MaterializationHasher hashes) {
        this.entities = entities;
        this.materializations = materializations;
        this.artifacts = artifacts;
        this.hashes = hashes;
    }

    @Transactional(readOnly = true)
    public Result execute(Command command) {
        String value = command.applicationCode();
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException("applicationCode is required", "applicationCode");
        }
        Code application = new Code(value.trim());
        List<Artifact> carriers = artifacts.findByApplication(application);
        List<Finding> findings = new ArrayList<>();
        for (Materialization materialization : materializations.findByApplication(application)) {
            String ref = hashes.of(materialization).ref();
            checkVersion(materialization, ref, findings);
            checkArtifact(materialization, carriers, ref, findings);
        }
        return new Result(List.copyOf(findings));
    }

    private void checkVersion(Materialization materialization, String ref, List<Finding> findings) {
        entities.findCurrent(materialization.entityCode())
                .filter(current -> current.version().compareTo(materialization.entityVersion()) > 0)
                .ifPresent(current -> findings.add(new Finding(OUTDATED_VERSION, ref, ERROR,
                        current.version().toString(), materialization.entityVersion().toString())));
    }

    private void checkArtifact(Materialization materialization, List<Artifact> carriers, String ref,
                               List<Finding> findings) {
        List<Artifact> linked = carriers.stream()
                .filter(carrier -> carrier.materializationId().equals(materialization.id()))
                .toList();
        if (linked.isEmpty()) {
            findings.add(new Finding(MISSING_ARTIFACT, ref, ERROR, "artifact exists", "missing"));
            return;
        }
        String expected = hashes.of(materialization).contentHash();
        for (Artifact artifact : linked) {
            if (!expected.equals(artifact.contentHash())) {
                findings.add(new Finding(HASH_MISMATCH, ref, ERROR, expected, artifact.contentHash()));
            }
        }
    }
}
