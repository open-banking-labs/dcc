package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.search.SearchUseCase;

import java.util.List;

/** Search capability contributed by one metadata kind. */
public interface SearchKindHandler extends MetadataKindHandler {
    List<SearchUseCase.Hit> search(String query, int limit);
}
