package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.drift.DriftUseCase;
import cn.org.openbanking.dcc.client.DriftRequest;
import cn.org.openbanking.dcc.client.DriftResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.V1)
public final class DriftController {

    private final DriftUseCase drift;
    private final ProtocolMapper mapper;

    public DriftController(DriftUseCase drift, ProtocolMapper mapper) {
        this.drift = drift;
        this.mapper = mapper;
    }

    @PostMapping("/drift")
    public DriftResponse detect(@RequestBody DriftRequest request) {
        return mapper.drift(drift.execute(mapper.driftCommand(request)));
    }
}
