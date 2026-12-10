package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.impact.ImpactUseCase;
import cn.org.openbanking.dcc.client.ImpactResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.V1)
public final class ImpactController {

    private final ImpactUseCase impact;
    private final ProtocolMapper mapper;

    public ImpactController(ImpactUseCase impact, ProtocolMapper mapper) {
        this.impact = impact;
        this.mapper = mapper;
    }

    @GetMapping("/impact")
    public ImpactResponse impact(@RequestParam String kind, @RequestParam String code,
                                 @RequestParam(defaultValue = "DEPRECATE") String change) {
        return mapper.impact(impact.execute(mapper.impactCommand(kind, code, change)));
    }
}
