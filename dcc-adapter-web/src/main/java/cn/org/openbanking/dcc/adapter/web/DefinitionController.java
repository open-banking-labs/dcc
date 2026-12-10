package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.list.ListUseCase;
import cn.org.openbanking.dcc.client.ApplyRequest;
import cn.org.openbanking.dcc.client.ApplyResponse;
import cn.org.openbanking.dcc.client.DescribeResponse;
import cn.org.openbanking.dcc.client.EntityRequest;
import cn.org.openbanking.dcc.client.ListResponse;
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
import java.util.Map;

@RestController
@RequestMapping(ApiPaths.V1)
public final class DefinitionController {

    private final ApplyUseCase apply;
    private final DescribeUseCase describe;
    private final ValidateUseCase validate;
    private final ListUseCase list;
    private final ProtocolMapper mapper;

    public DefinitionController(ApplyUseCase apply, DescribeUseCase describe, ValidateUseCase validate,
                                ListUseCase list, ProtocolMapper mapper) {
        this.apply = apply;
        this.describe = describe;
        this.validate = validate;
        this.list = list;
        this.mapper = mapper;
    }

    @GetMapping("/concepts")
    public ListResponse<ListResponse.Entry> listConcepts(@RequestParam(required = false) String query,
                                                         @RequestParam(defaultValue = "50") int limit) {
        return mapper.list(list.concepts(query, limit));
    }

    @PostMapping("/concepts")
    public ResponseEntity<ApplyResponse> createConcept(@RequestBody Map<String, Object> body) {
        return created("/concepts", ApplyRequest.fromBody(MetadataKind.CONCEPT.name(), body));
    }

    @GetMapping("/concepts/{code}")
    public DescribeResponse getConcept(@PathVariable String code) {
        return mapper.describe(describe.execute(new DescribeUseCase.Command(MetadataKind.CONCEPT, code, null)));
    }

    @GetMapping("/dictionaries")
    public ListResponse<ListResponse.Entry> listDictionaries(@RequestParam(required = false) String query,
                                                             @RequestParam(defaultValue = "50") int limit) {
        return mapper.list(list.dictionaries(query, limit));
    }

    @PostMapping("/dictionaries")
    public ResponseEntity<ApplyResponse> createDictionary(@RequestBody Map<String, Object> body) {
        return created("/dictionaries", ApplyRequest.fromBody(MetadataKind.DICTIONARY.name(), body));
    }

    @GetMapping("/dictionaries/{code}")
    public DescribeResponse getDictionary(@PathVariable String code) {
        return mapper.describe(describe.execute(new DescribeUseCase.Command(MetadataKind.DICTIONARY, code, null)));
    }

    @GetMapping("/entities")
    public ListResponse<ListResponse.Entry> listEntities(@RequestParam(required = false) String query,
                                                         @RequestParam(defaultValue = "50") int limit) {
        return mapper.list(list.entities(query, limit));
    }

    @PostMapping("/entities")
    public ResponseEntity<ApplyResponse> createEntity(@RequestBody Map<String, Object> body) {
        return created("/entities", ApplyRequest.fromBody(MetadataKind.ENTITY.name(), body));
    }

    @GetMapping("/entities/{code}")
    public DescribeResponse getEntity(@PathVariable String code,
                                      @RequestParam(required = false) String version) {
        return mapper.describe(describe.execute(new DescribeUseCase.Command(MetadataKind.ENTITY, code, version)));
    }

    @GetMapping("/entities/{code}/versions")
    public ListResponse<ListResponse.Version> listEntityVersions(@PathVariable String code) {
        return mapper.versions(list.versions(code));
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
