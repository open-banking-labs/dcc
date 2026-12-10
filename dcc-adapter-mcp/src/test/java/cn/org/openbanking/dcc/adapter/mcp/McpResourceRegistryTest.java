package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.domain.catalog.DictionaryCatalog;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Oversized resource bodies and the dictionary-group projection. */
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

    @Test
    void groupIsThePartBeforeTheFirstDotAndADotlessCodeIsItsOwnGroup() {
        assertThat(McpResourceRegistry.groupOf("phone.mobile")).isEqualTo("phone");
        assertThat(McpResourceRegistry.groupOf("phone")).isEqualTo("phone");
    }

    @Test
    void groupItemsAreFilteredAndSortedByCode() {
        DictionaryItem mobile = dictionary("phone.mobile");
        DictionaryItem work = dictionary("phone.work");
        DictionaryItem email = dictionary("email");

        List<DictionaryItem> items = McpResourceRegistry.itemsOfGroup("phone",
                List.of(work, email, mobile));

        assertThat(items).extracting(item -> item.code().value())
                .containsExactly("phone.mobile", "phone.work");
        Map<String, Object> view = McpResourceRegistry.groupView("phone", items);
        assertThat(view).containsEntry("group", "phone");
        List<?> rendered = (List<?>) view.get("items");
        assertThat(rendered).hasSize(2);
        Map<?, ?> first = (Map<?, ?>) rendered.get(0);
        assertThat(first.get("code")).isEqualTo("phone.mobile");
        assertThat(first.get("name")).isEqualTo("名称");
        assertThat(first.get("dataType")).isEqualTo("STRING");
        assertThat(first.get("length")).isEqualTo(32);
        assertThat(first.get("required")).isEqualTo(true);
        assertThat(first.get("sensitivity")).isEqualTo("INTERNAL");
        assertThat(first.get("status")).isEqualTo("DRAFT");
    }

    @Test
    void anEmptyGroupStillRendersAValidBody() {
        Map<String, Object> view = McpResourceRegistry.groupView("phone", List.of());

        assertThat(view).containsEntry("group", "phone");
        assertThat((List<?>) view.get("items")).isEmpty();
    }

    private static DictionaryItem dictionary(String code) {
        return DictionaryItem.create(UUID.randomUUID(), new Code(code), "名称", DataType.STRING,
                32, null, null, true, null, List.of(), Sensitivity.INTERNAL, EMPTY_CATALOG);
    }

    private static final DictionaryCatalog EMPTY_CATALOG = new DictionaryCatalog() {
        @Override
        public Optional<DictionaryItem> findByCode(Code code) {
            return Optional.empty();
        }

        @Override
        public List<Reference> referencesOf(Code dictionaryCode) {
            return List.of();
        }
    };
}
