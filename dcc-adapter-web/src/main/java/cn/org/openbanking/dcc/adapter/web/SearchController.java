package cn.org.openbanking.dcc.adapter.web;

import cn.org.openbanking.dcc.app.search.SearchUseCase;
import cn.org.openbanking.dcc.client.SearchResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(ApiPaths.V1)
public final class SearchController {

    private final SearchUseCase search;
    private final ProtocolMapper mapper;

    public SearchController(SearchUseCase search, ProtocolMapper mapper) {
        this.search = search;
        this.mapper = mapper;
    }

    @GetMapping("/search")
    public SearchResponse search(@RequestParam(name = "query", required = false) String query,
                                 @RequestParam(name = "q", required = false) String legacyQuery,
                                 @RequestParam(required = false) List<String> kinds,
                                 @RequestParam(defaultValue = "10") int limit) {
        String text = query == null ? legacyQuery : query;
        return mapper.search(search.execute(new SearchUseCase.Command(text, kinds, limit)));
    }
}
