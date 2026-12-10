package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.artifact.ArtifactUseCase;
import cn.org.openbanking.dcc.client.ArtifactResponse;
import cn.org.openbanking.dcc.client.ListResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.V1)
public final class ArtifactController {

    private final ArtifactUseCase artifacts;
    private final ProtocolMapper mapper;

    public ArtifactController(ArtifactUseCase artifacts, ProtocolMapper mapper) {
        this.artifacts = artifacts;
        this.mapper = mapper;
    }

    @GetMapping("/artifacts")
    public ListResponse<ArtifactResponse> list(@RequestParam String application) {
        return mapper.artifacts(artifacts.findByApplication(application));
    }
}
