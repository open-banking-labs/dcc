package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.app.search.SearchUseCase;
import org.springframework.stereotype.Component;

import java.util.Map;

/** MCP tool {@code search}: find reusable concepts, dictionaries and entities. */
@Component
public final class SearchTool implements DccTool {

    private static final String SCHEMA = """
            {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","properties":{"query":{"type":"string","description":"自然语言查询，如「客户手机号」"},"kinds":{"type":"array","items":{"type":"string"},"description":"可选类型 CONCEPT/DICTIONARY/ENTITY；留空查全部"},"limit":{"type":"integer","format":"int32","description":"最多返回条数，默认 10"}},"required":["query","kinds","limit"]}
            """;

    private final SearchUseCase search;
    private final McpProtocolMapper mapper;

    public SearchTool(SearchUseCase search, McpProtocolMapper mapper) {
        this.search = search;
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "search";
    }

    @Override
    public String title() {
        return "复用检查";
    }

    @Override
    public String description() {
        return """
                什么时候用：准备新建概念、字段、字典项、实体、表或接口之前，先查有没有可复用的定义。
                什么时候不用：已知 code 要看完整定义 → describe；要算影响面 → impact。
                一个示例：{"query":"客户手机号","kinds":["DICTIONARY"],"limit":10}
                错误码：VALIDATION_FAILED。usageCount 是真实引用条数，是复用决策的主要依据。
                """;
    }

    @Override
    public String inputSchema() {
        return SCHEMA;
    }

    @Override
    public Object call(Map<String, Object> arguments) {
        return DccToolSupport.call(() -> mapper.search(search.execute(new SearchUseCase.Command(
                DccToolSupport.requiredString(arguments, "query"),
                DccToolSupport.stringList(arguments, "kinds"),
                DccToolSupport.integer(arguments, "limit", 10)))));
    }
}
