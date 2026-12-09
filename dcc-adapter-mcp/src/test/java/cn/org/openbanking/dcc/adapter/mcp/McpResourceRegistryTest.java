package cn.org.openbanking.dcc.adapter.mcp;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** Oversized resource bodies stay inside the 32KB contract and carry a usable hint. */
class McpResourceRegistryTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void oversizedBodyIsReplacedByATruncatedJsonEnvelope() {
        String huge = "{\"fields\":[\"" + "x".repeat(40_000) + "\"]}";

        String rendered = McpResourceRegistry.fit(mapper, "meta://entity/customer@1.0.0", huge);

        assertThat(rendered.getBytes(StandardCharsets.UTF_8).length)
                .isLessThanOrEqualTo(McpResourceRegistry.MAX_CONTENT_BYTES);
        JsonNode node = mapper.readTree(rendered);
        assertThat(node.get("truncated").asBoolean()).isTrue();
        assertThat(node.get("uri").asText()).isEqualTo("meta://entity/customer@1.0.0");
        assertThat(node.get("message").asText()).contains("32KB").contains("meta://entity/{code}/fields");
        assertThat(node.get("excerpt").asText()).isNotEmpty();
    }

    @Test
    void smallBodyIsReturnedUnchanged() {
        String body = "{\"code\":\"customer\"}";

        assertThat(McpResourceRegistry.fit(mapper, "meta://entity/customer@1.0.0", body)).isEqualTo(body);
    }
}
