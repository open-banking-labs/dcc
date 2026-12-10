package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.app.ApplyMode;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import cn.org.openbanking.dcc.app.publish.PublishUseCase;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CompleteRequest;
import io.modelcontextprotocol.spec.McpSchema.CompleteRequest.CompleteArgument;
import io.modelcontextprotocol.spec.McpSchema.CompleteResult;
import io.modelcontextprotocol.spec.McpSchema.GetPromptRequest;
import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.Prompt;
import io.modelcontextprotocol.spec.McpSchema.PromptMessage;
import io.modelcontextprotocol.spec.McpSchema.PromptReference;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceRequest;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceResult;
import io.modelcontextprotocol.spec.McpSchema.ResourceReference;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.TextResourceContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Real MCP protocol coverage for the contract's Resources and Prompts: initialize, list templates,
 * read, list prompts and get a prompt over the actual streamable HTTP endpoint.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:dcc-mcp-resources;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;"
                + "DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
        "dcc.export.recovery.enabled=false"
})
class McpResourcePromptProtocolTest {

    private static final List<String> RESOURCE_TEMPLATES = List.of(
            "meta://concept/{code}",
            "meta://dictionary/{code}",
            "meta://dictionary/{group}",
            "meta://entity/{code}@{version}",
            "meta://entity/{code}/fields",
            "meta://table/{application}/{name}",
            "meta://api/{application}/{code}");

    @LocalServerPort
    private int port;

    @Autowired
    private JsonMapper json;

    @Autowired
    private ApplyUseCase apply;

    @Autowired
    private PublishUseCase publish;

    @Autowired
    private MapUseCase map;

    private McpSyncClient client;

    @BeforeEach
    void connect() {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://localhost:" + port)
                .endpoint("/mcp")
                .jsonMapper(new JacksonMcpJsonMapper(json))
                .build();
        client = McpClient.sync(transport)
                .clientInfo(McpSchema.Implementation.builder("dcc-protocol-test", "1.0.0").build())
                .requestTimeout(Duration.ofSeconds(15))
                .build();
        client.initialize();
    }

    @AfterEach
    void disconnect() {
        if (client != null) {
            client.closeGracefully();
        }
    }

    @Test
    void resourceTemplatesExposeTheSevenContractUris() {
        List<McpSchema.ResourceTemplate> templates = client.listResourceTemplates().resourceTemplates();

        assertThat(templates).extracting(McpSchema.ResourceTemplate::uriTemplate)
                .containsExactlyInAnyOrderElementsOf(RESOURCE_TEMPLATES);
        assertThat(templates).allSatisfy(template -> {
            assertThat(template.name()).isNotBlank();
            assertThat(template.description()).isNotBlank();
            assertThat(template.mimeType()).isEqualTo("application/json");
        });
        assertThat(client.listResources().resources()).isEmpty();
        assertThat(client.getServerCapabilities().resources()).isNotNull();
        assertThat(client.getServerCapabilities().prompts()).isNotNull();
        assertThat(client.getServerCapabilities().completions()).isNotNull();
    }

    @Test
    void readingAnExistingEntityReturnsJsonWithExpandedFields() throws Exception {
        Seeded seed = seedEntity();

        ReadResourceResult result = client.readResource(new ReadResourceRequest(
                "meta://entity/" + seed.entity() + "@1.0.0"));

        assertThat(result.contents()).hasSize(1);
        assertThat(result.contents().get(0)).isInstanceOf(TextResourceContents.class);
        TextResourceContents contents = (TextResourceContents) result.contents().get(0);
        assertThat(contents.mimeType()).isEqualTo("application/json");

        JsonNode body = json.readTree(contents.text());
        assertThat(body.get("kind").asText()).isEqualTo("ENTITY");
        assertThat(body.get("code").asText()).isEqualTo(seed.entity());
        assertThat(body.get("version").asText()).isEqualTo("1.0.0");
        assertThat(body.get("fields").isArray()).isTrue();
        JsonNode field = body.get("fields").get(0);
        assertThat(field.get("code").asText()).isEqualTo(seed.mobileField());
        assertThat(field.get("dataType").asText()).isEqualTo("STRING");
        assertThat(field.get("dictionary").get("code").asText()).isEqualTo(seed.dictionary());
        assertThat(field.get("dictionary").get("dataType").asText()).isEqualTo("STRING");
        assertThat(field.get("dictionary").get("length").asInt()).isEqualTo(32);
        assertThat(body.get("references").isArray()).isTrue();
    }

    @Test
    void readingEntityFieldsResourceReturnsOnlyTheFieldList() throws Exception {
        Seeded seed = seedEntity();

        ReadResourceResult result = client.readResource(new ReadResourceRequest(
                "meta://entity/" + seed.entity() + "/fields"));

        JsonNode body = json.readTree(((TextResourceContents) result.contents().get(0)).text());
        assertThat(body.get("code").asText()).isEqualTo(seed.entity());
        assertThat(body.get("fields").isArray()).isTrue();
        assertThat(body.get("fields").get(0).get("dictionary").get("pattern").isNull()).isTrue();
    }

    @Test
    void readingADictionaryGroupReturnsItsItems() throws Exception {
        apply.execute(new ApplyUseCase.Command(MetadataKind.DICTIONARY,
                Map.of("code", "phone.mobile", "name", "手机号", "dataType", "STRING", "length", 32,
                        "required", true, "sensitivity", "CONFIDENTIAL"),
                ApplyMode.CREATE, "test: seed dictionary group"));
        publish.execute(MetadataKind.DICTIONARY, "phone.mobile");

        ReadResourceResult result = client.readResource(new ReadResourceRequest(
                "meta://dictionary/phone"));

        JsonNode body = json.readTree(((TextResourceContents) result.contents().get(0)).text());
        assertThat(body.get("group").asText()).isEqualTo("phone");
        assertThat(body.get("items").isArray()).isTrue();

        List<String> codes = new ArrayList<>();
        body.get("items").forEach(item -> codes.add(item.get("code").asText()));
        assertThat(codes).isSorted().contains("phone.mobile");

        JsonNode mobile = null;
        for (JsonNode item : body.get("items")) {
            if ("phone.mobile".equals(item.get("code").asText())) {
                mobile = item;
            }
        }
        assertThat(mobile).isNotNull();
        assertThat(mobile.get("name").asText()).isEqualTo("手机号");
        assertThat(mobile.get("dataType").asText()).isEqualTo("STRING");
        assertThat(mobile.get("length").asInt()).isEqualTo(32);
        assertThat(mobile.get("required").asBoolean()).isTrue();
        assertThat(mobile.get("enumValues").isArray()).isTrue();
        assertThat(mobile.get("sensitivity").asText()).isEqualTo("CONFIDENTIAL");
        assertThat(mobile.get("status").asText()).isEqualTo("ACTIVE");
    }

    @Test
    void anExactDictionaryCodeWinsOverItsGroup() throws Exception {
        Seeded seed = seedEntity();

        ReadResourceResult result = client.readResource(new ReadResourceRequest(
                "meta://dictionary/" + seed.dictionary()));

        JsonNode body = json.readTree(((TextResourceContents) result.contents().get(0)).text());
        assertThat(body.get("kind").asText()).isEqualTo("DICTIONARY");
        assertThat(body.get("code").asText()).isEqualTo(seed.dictionary());
        assertThat(body.get("dataType").asText()).isEqualTo("STRING");
    }

    @Test
    void missingDictionaryGroupIsResourceNotFound() {
        assertThatThrownBy(() -> client.readResource(new ReadResourceRequest(
                "meta://dictionary/absentgroup" + suffix())))
                .isInstanceOf(McpError.class)
                .satisfies(error -> assertThat(((McpError) error).getJsonRpcError().code())
                        .isEqualTo(McpSchema.ErrorCodes.RESOURCE_NOT_FOUND));
    }

    @Test
    void completionReturnsEntityCandidatesForPromptEntityCode() {
        Seeded seed = seedEntity();

        CompleteResult result = completePrompt("generate-table", "entityCode", seed.entity());

        assertThat(result.completion().values()).contains(seed.entity());
        assertThat(result.completion().hasMore()).isFalse();

        CompleteResult none = completePrompt("generate-table", "entityCode", "zz-absent-" + suffix());
        assertThat(none.completion().values()).isEmpty();
    }

    @Test
    void completionReturnsDictionaryCodesAndGroupsForResourceTemplates() {
        Seeded seed = seedEntity();

        CompleteResult codes = completeResource("meta://dictionary/{code}", "code", seed.dictionary());
        assertThat(codes.completion().values()).contains(seed.dictionary());

        CompleteResult groups = completeResource("meta://dictionary/{group}", "group", "pho");
        assertThat(groups.completion().values()).contains("phone");
    }

    @Test
    void completionReturnsEntityCodesForEntityResourceTemplates() {
        Seeded seed = seedEntity();

        assertThat(completeResource("meta://entity/{code}@{version}", "code", seed.entity())
                .completion().values()).contains(seed.entity());
        assertThat(completeResource("meta://entity/{code}/fields", "code", seed.entity())
                .completion().values()).contains(seed.entity());
    }

    @Test
    void completionReturnsApplicationCodesForPromptAndResourceTemplates() {
        Seeded seed = seedEntity();
        String application = "crm." + seed.id();
        map.execute(new MapUseCase.Command(seed.entity(), "1.0.0", application, TargetKind.TABLE,
                "customer_" + seed.id(),
                List.of(new MapUseCase.MappingCommand(seed.mobileField(), "mobile", null, null, null,
                        Masking.PARTIAL, false)),
                List.of(), "POSTGRESQL"));

        assertThat(completePrompt("review-change", "applicationCode", application)
                .completion().values()).contains(application);
        assertThat(completeResource("meta://table/{application}/{name}", "application", application)
                .completion().values()).contains(application);
        assertThat(completeResource("meta://api/{application}/{code}", "application", application)
                .completion().values()).contains(application);
    }

    private CompleteResult completePrompt(String prompt, String argument, String value) {
        return client.completeCompletion(new CompleteRequest(new PromptReference(prompt),
                new CompleteArgument(argument, value)));
    }

    private CompleteResult completeResource(String template, String argument, String value) {
        return client.completeCompletion(new CompleteRequest(new ResourceReference(template),
                new CompleteArgument(argument, value)));
    }

    @Test
    void readingAMaterializedTableReturnsColumnsAndArtifactHash() throws Exception {
        Seeded seed = seedEntity();
        String application = "crm." + seed.id();
        String table = "customer_" + seed.id();
        map.execute(new MapUseCase.Command(seed.entity(), "1.0.0", application, TargetKind.TABLE, table,
                List.of(new MapUseCase.MappingCommand(seed.mobileField(), "mobile", null, null, null,
                        Masking.PARTIAL, false)),
                List.of(), "POSTGRESQL"));

        ReadResourceResult result = client.readResource(new ReadResourceRequest(
                "meta://table/" + application + "/" + table));

        JsonNode body = json.readTree(((TextResourceContents) result.contents().get(0)).text());
        assertThat(body.get("kind").asText()).isEqualTo("TABLE");
        assertThat(body.get("application").asText()).isEqualTo(application);
        assertThat(body.get("name").asText()).isEqualTo(table);
        assertThat(body.get("entityCode").asText()).isEqualTo(seed.entity());
        assertThat(body.get("fields").get(0).get("name").asText()).isEqualTo("mobile");
        assertThat(body.get("fields").get(0).get("dictionary").get("dataType").asText()).isEqualTo("STRING");
        assertThat(body.get("artifact").get("contentHash").asText()).startsWith("sha256:");
    }

    @Test
    void unknownResourceUriIsResourceNotFound() {
        assertThatThrownBy(() -> client.readResource(new ReadResourceRequest("meta://unknown/x")))
                .isInstanceOf(McpError.class)
                .satisfies(error -> assertThat(((McpError) error).getJsonRpcError().code())
                        .isEqualTo(McpSchema.ErrorCodes.RESOURCE_NOT_FOUND));
    }

    @Test
    void missingEntityInsideAMatchingTemplateIsResourceNotFound() {
        assertThatThrownBy(() -> client.readResource(new ReadResourceRequest(
                "meta://concept/absent." + suffix())))
                .isInstanceOf(McpError.class)
                .satisfies(error -> assertThat(((McpError) error).getJsonRpcError().code())
                        .isEqualTo(McpSchema.ErrorCodes.RESOURCE_NOT_FOUND));
    }

    @Test
    void promptsListAndGetReturnTheTwoContractPrompts() {
        List<Prompt> prompts = client.listPrompts().prompts();

        assertThat(prompts).extracting(Prompt::name)
                .containsExactlyInAnyOrder("generate-table", "review-change");
        assertThat(prompts).allSatisfy(prompt -> {
            assertThat(prompt.description()).isNotBlank();
            assertThat(prompt.arguments()).isNotEmpty();
        });

        GetPromptResult generated = client.getPrompt(new GetPromptRequest("generate-table", Map.of(
                "entityCode", "customer", "entityVersion", "1.2.0",
                "applicationCode", "crm", "targetName", "customer")));
        String generatedText = text(generated);
        assertThat(generatedText).contains("validate").contains("map").contains("generate")
                .contains("customer@1.2.0").contains("不得跳步");

        GetPromptResult review = client.getPrompt(new GetPromptRequest("review-change",
                Map.of("changeRequestId", "cr-protocol-1")));
        String reviewText = text(review);
        assertThat(reviewText).contains("cr-protocol-1").contains("BREAKING").contains("impact")
                .contains("APPROVE");
    }

    private static String text(GetPromptResult result) {
        PromptMessage message = result.messages().get(0);
        return ((TextContent) message.content()).text();
    }

    private Seeded seedEntity() {
        String id = suffix();
        String concept = "customer.concept." + id;
        apply.execute(new ApplyUseCase.Command(MetadataKind.CONCEPT,
                Map.of("code", concept, "name", "客户", "definition", "银行客户"),
                ApplyMode.CREATE, "test: seed concept"));
        publish.execute(MetadataKind.CONCEPT, concept);

        String dictionary = "phone.mobile." + id;
        apply.execute(new ApplyUseCase.Command(MetadataKind.DICTIONARY,
                Map.of("code", dictionary, "name", "手机号", "dataType", "STRING", "length", 32,
                        "required", true, "sensitivity", "CONFIDENTIAL"),
                ApplyMode.CREATE, "test: seed dictionary"));
        publish.execute(MetadataKind.DICTIONARY, dictionary);

        String entity = "customer." + id;
        String mobile = entity + ".mobile";
        apply.execute(new ApplyUseCase.Command(MetadataKind.ENTITY,
                Map.of("code", entity, "conceptCode", concept, "name", "客户实体",
                        "fields", List.of(Map.of("code", mobile, "name", "手机号",
                                "dictionaryCode", dictionary, "required", true, "identity", true,
                                "sensitivity", "CONFIDENTIAL"))),
                ApplyMode.CREATE, "test: seed entity"));
        publish.execute(MetadataKind.ENTITY, entity);
        return new Seeded(id, dictionary, entity, mobile);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private record Seeded(String id, String dictionary, String entity, String mobileField) {
    }
}
