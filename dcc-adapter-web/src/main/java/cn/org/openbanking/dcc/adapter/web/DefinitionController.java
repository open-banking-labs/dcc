package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.client.ApplyRequest;
import cn.org.openbanking.dcc.client.ApplyResponse;
import cn.org.openbanking.dcc.client.ConceptRequest;
import cn.org.openbanking.dcc.client.DescribeResponse;
import cn.org.openbanking.dcc.client.DictionaryRequest;
import cn.org.openbanking.dcc.client.EntityRequest;
import cn.org.openbanking.dcc.client.ValidateResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/v1")
public final class DefinitionController {

    private final ApplyUseCase apply;
    private final DescribeUseCase describe;
    private final ValidateUseCase validate;
    private final ProtocolMapper mapper;

    public DefinitionController(ApplyUseCase apply, DescribeUseCase describe, ValidateUseCase validate,
                                ProtocolMapper mapper) {
        this.apply = apply;
        this.describe = describe;
        this.validate = validate;
        this.mapper = mapper;
    }

    @PostMapping("/concepts")
    public ResponseEntity<ApplyResponse> createConcept(@RequestBody ConceptRequest request,
                                                       @RequestParam(defaultValue = "CREATE") String mode,
                                                       @RequestParam(defaultValue = "api: create concept") String message) {
        return created("/concepts", new ApplyRequest(MetadataKind.CONCEPT.name(), request, mode, message));
    }

    @GetMapping("/concepts/{code}")
    public DescribeResponse getConcept(@PathVariable String code) {
        return mapper.describe(describe.execute(new DescribeUseCase.Command(MetadataKind.CONCEPT, code, null)));
    }

    @PostMapping("/dictionaries")
    public ResponseEntity<ApplyResponse> createDictionary(@RequestBody DictionaryRequest request,
                                                          @RequestParam(defaultValue = "CREATE") String mode,
                                                          @RequestParam(defaultValue = "api: create dictionary")
                                                          String message) {
        return created("/dictionaries", new ApplyRequest(MetadataKind.DICTIONARY.name(), request, mode, message));
    }

    @GetMapping("/dictionaries/{code}")
    public DescribeResponse getDictionary(@PathVariable String code) {
        return mapper.describe(describe.execute(new DescribeUseCase.Command(MetadataKind.DICTIONARY, code, null)));
    }

    @PostMapping("/entities")
    public ResponseEntity<ApplyResponse> createEntity(@RequestBody EntityRequest request,
                                                      @RequestParam(defaultValue = "CREATE") String mode,
                                                      @RequestParam(defaultValue = "api: create entity") String message) {
        return created("/entities", new ApplyRequest(MetadataKind.ENTITY.name(), request, mode, message));
    }

    @GetMapping("/entities/{code}")
    public DescribeResponse getEntity(@PathVariable String code,
                                      @RequestParam(required = false) String version) {
        return mapper.describe(describe.execute(new DescribeUseCase.Command(MetadataKind.ENTITY, code, version)));
    }

    @PostMapping("/entities/validate")
    public ValidateResponse validateEntity(@RequestBody EntityRequest request) {
        return mapper.validate(validate.execute(mapper.validateCommand(MetadataKind.ENTITY.name(), request,
                request.baseVersion())));
    }

    private ResponseEntity<ApplyResponse> created(String path, ApplyRequest request) {
        ApplyResponse body = mapper.apply(apply.execute(mapper.applyCommand(request)));
        return ResponseEntity.created(URI.create("/api/v1" + path + "/" + body.code())).body(body);
    }
}
