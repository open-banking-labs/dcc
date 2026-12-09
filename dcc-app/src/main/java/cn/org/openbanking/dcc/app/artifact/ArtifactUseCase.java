package cn.org.openbanking.dcc.app.artifact;

import cn.org.openbanking.dcc.domain.artifact.ArtifactStore;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Read side for derived L4 carriers; the same use case serves every adapter. */
public class ArtifactUseCase {

    public record View(String code, String ref, String kind, String contentHash) {
    }

    private final ArtifactStore artifacts;

    public ArtifactUseCase(ArtifactStore artifacts) {
        this.artifacts = artifacts;
    }

    @Transactional(readOnly = true)
    public List<View> findByApplication(String application) {
        if (application == null || application.isBlank()) {
            throw new ValidationFailedException("application is required", "application");
        }
        return artifacts.findByApplication(new Code(application.trim())).stream()
                .map(artifact -> new View(artifact.id().toString(), artifact.ref(), artifact.kind().name(),
                        artifact.contentHash()))
                .toList();
    }
}
