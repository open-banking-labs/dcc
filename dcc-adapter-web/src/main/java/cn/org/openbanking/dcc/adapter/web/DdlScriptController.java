package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.ddl.DdlScriptUseCase;
import cn.org.openbanking.dcc.client.DdlScriptResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** REST view of the tenant's DDL migration history; reads the shared app use case. */
@RestController
@RequestMapping(ApiPaths.V1 + "/ddl-scripts")
public final class DdlScriptController {

    private final DdlScriptUseCase scripts;
    private final ProtocolMapper mapper;

    public DdlScriptController(DdlScriptUseCase scripts, ProtocolMapper mapper) {
        this.scripts = scripts;
        this.mapper = mapper;
    }

    @GetMapping
    public List<DdlScriptResponse> list(@RequestParam(required = false) String applicationCode,
                                        @RequestParam(required = false) String targetRef) {
        return scripts.list(applicationCode, targetRef).stream().map(mapper::ddlScript).toList();
    }
}
