package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.publish.PublishUseCase;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.V1)
public class PublishController {

    private final PublishUseCase publish;

    public PublishController(PublishUseCase publish) {
        this.publish = publish;
    }

    @PostMapping("/concepts/{code}/publish")
    public PublishUseCase.Result publishConcept(@PathVariable String code) {
        return publish.execute(MetadataKind.CONCEPT, code);
    }

    @PostMapping("/dictionaries/{code}/publish")
    public PublishUseCase.Result publishDictionary(@PathVariable String code) {
        return publish.execute(MetadataKind.DICTIONARY, code);
    }

    @PostMapping("/entities/{code}/publish")
    public PublishUseCase.Result publishEntity(@PathVariable String code) {
        return publish.execute(MetadataKind.ENTITY, code);
    }
}
