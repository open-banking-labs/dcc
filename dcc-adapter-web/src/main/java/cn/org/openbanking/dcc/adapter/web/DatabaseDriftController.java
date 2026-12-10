package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.drift.DatabaseDriftUseCase;
import cn.org.openbanking.dcc.client.DatabaseDriftRequest;
import cn.org.openbanking.dcc.client.DatabaseDriftResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST entry point for the shared database drift use case. MCP deliberately has no equivalent. */
@RestController
@RequestMapping(ApiPaths.V1 + "/drift")
public final class DatabaseDriftController {

    private final DatabaseDriftUseCase drift;
    private final ProtocolMapper mapper;

    public DatabaseDriftController(DatabaseDriftUseCase drift, ProtocolMapper mapper) {
        this.drift = drift;
        this.mapper = mapper;
    }

    @PostMapping("/database")
    public DatabaseDriftResponse detect(@RequestBody DatabaseDriftRequest request) {
        return mapper.databaseDrift(drift.execute(mapper.databaseDriftCommand(request)));
    }
}
