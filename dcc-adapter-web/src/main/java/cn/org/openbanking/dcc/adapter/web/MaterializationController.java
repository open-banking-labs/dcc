package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.list.ListUseCase;
import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import cn.org.openbanking.dcc.client.ListResponse;
import cn.org.openbanking.dcc.client.MapRequest;
import cn.org.openbanking.dcc.client.MapResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.V1)
public final class MaterializationController {

    private final MapUseCase map;
    private final ListUseCase list;
    private final ProtocolMapper mapper;

    public MaterializationController(MapUseCase map, ListUseCase list, ProtocolMapper mapper) {
        this.map = map;
        this.list = list;
        this.mapper = mapper;
    }

    @GetMapping("/materializations")
    public ListResponse<ListResponse.Materialization> listMaterializations(
            @RequestParam(required = false) String application) {
        return mapper.materializations(list.materializations(application));
    }

    @PostMapping("/materializations")
    public MapResponse materialize(@RequestBody MapRequest request) {
        return mapper.map(map.execute(mapper.mapCommand(request)));
    }
}
