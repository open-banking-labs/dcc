package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.generate.GenerateUseCase;
import cn.org.openbanking.dcc.client.GenerateRequest;
import cn.org.openbanking.dcc.client.GenerateResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.V1)
public final class GenerateController {

    private final GenerateUseCase generate;
    private final ProtocolMapper mapper;

    public GenerateController(GenerateUseCase generate, ProtocolMapper mapper) {
        this.generate = generate;
        this.mapper = mapper;
    }

    @PostMapping("/generate")
    public GenerateResponse generate(@RequestBody GenerateRequest request) {
        return mapper.generate(generate.execute(mapper.generateCommand(request)));
    }
}
