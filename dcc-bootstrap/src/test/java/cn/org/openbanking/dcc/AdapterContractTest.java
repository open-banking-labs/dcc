package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.adapter.mcp.McpToolRegistry;
import cn.org.openbanking.dcc.client.ApplyResponse;
import cn.org.openbanking.dcc.client.DriftResponse;
import cn.org.openbanking.dcc.client.GenerateResponse;
import cn.org.openbanking.dcc.client.MapResponse;
import cn.org.openbanking.dcc.client.SearchResponse;
import cn.org.openbanking.dcc.client.SearchResponse.SearchHit;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** S-01..S-06 through the real Spring context, H2 only, no Docker. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class AdapterContractTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private McpToolRegistry mcpTools;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JsonMapper mapper;

    @Autowired
    private TenantProvider tenants;

    private MockMvc mvc;

    @BeforeEach
    void setUpMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void defaultTenantIsSeededIdempotently() {
        assertThat(tenants.current()).isEqualTo(TenantId.of(DccApplication.DEFAULT_TENANT_ID));
        Integer rows = jdbc.queryForObject("select count(*) from tenant where code = 'default'", Integer.class);
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void s01AndS02_restCreateReturnsDraftAndDuplicateReturnsConflict() throws Exception {
        String code = "concept." + suffix();

        MvcResult created = mvc.perform(post("/api/v1/concepts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "客户", "definition", "银行客户",
                                "aliases", List.of("client")))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/concepts/" + code))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();

        mvc.perform(post("/api/v1/concepts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "客户"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CODE_DUPLICATE"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        mvc.perform(get("/api/v1/concepts/" + code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("客户"));
    }

    @Test
    void s03_validateReturnsStructuredViolations() throws Exception {
        String concept = activeConcept();
        String dictionary = activeDictionary("basic.uuid." + suffix(), "UUID", null, true, "INTERNAL");
        String code = "invalid." + suffix();

        mvc.perform(post("/api/v1/entities/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(entity(code, concept, List.of(
                                field(code + ".id1", dictionary, true, "INTERNAL"),
                                field(code + ".id2", dictionary, true, "INTERNAL"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.violations[0].code").value("IDENTITY_AMBIGUOUS"))
                .andExpect(jsonPath("$.violations[0].fix").isNotEmpty());
    }

    @Test
    void s06_unknownKindIsValidationFailed() throws Exception {
        mvc.perform(get("/api/v1/search").param("q", "客户").param("kinds", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.violations[0]").value("kinds"));
    }

    @Test
    void s04_sameSearchRequestThroughRestAndMcpReturnsIdenticalHits() throws Exception {
        Seed seed = seedEntity();

        MvcResult rest = mvc.perform(get("/api/v1/search")
                        .param("q", seed.dictionary())
                        .param("kinds", "DICTIONARY")
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andReturn();
        SearchResponse restBody = mapper.readValue(rest.getResponse().getContentAsString(), SearchResponse.class);
        SearchResponse.SearchHit restHit = restBody.results().stream()
                .filter(hit -> hit.code().equals(seed.dictionary()))
                .findFirst().orElseThrow();

        Object raw = call("search", args("query", seed.dictionary(), "kinds", List.of("DICTIONARY"),
                "limit", 10));
        assertThat(raw).isInstanceOf(SearchResponse.class);
        SearchResponse.SearchHit mcpHit = ((SearchResponse) raw).results().stream()
                .filter(hit -> hit.code().equals(seed.dictionary()))
                .findFirst().orElseThrow();

        assertThat(mcpHit.code()).isEqualTo(restHit.code());
        assertThat(mcpHit.name()).isEqualTo(restHit.name());
        assertThat(mcpHit.usageCount()).isEqualTo(restHit.usageCount());
        assertThat(restHit.usageCount()).isGreaterThan(0);
    }

    @Test
    void listEndpointsReturnEmptyAndSeededDefinitions() throws Exception {
        String unique = suffix();
        mvc.perform(get("/api/v1/concepts").param("query", "absent." + unique))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/v1/dictionaries").param("query", "absent." + unique))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/v1/entities").param("query", "absent." + unique))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));

        String concept = activeConcept();
        String dictionary = activeDictionary("phone.mobile." + unique, "STRING", 32, true, "INTERNAL");
        Seed seed = seedEntity();

        mvc.perform(get("/api/v1/concepts").param("query", concept))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].code").value(concept))
                .andExpect(jsonPath("$.items[0].kind").value("CONCEPT"));
        mvc.perform(get("/api/v1/dictionaries").param("query", dictionary))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].code").value(dictionary))
                .andExpect(jsonPath("$.items[0].summary").isNotEmpty());
        mvc.perform(get("/api/v1/entities").param("query", seed.entity()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].code").value(seed.entity()))
                .andExpect(jsonPath("$.items[0].version").value("1.0.0"));
        mvc.perform(get("/api/v1/concepts").param("limit", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(org.hamcrest.Matchers.lessThanOrEqualTo(200)));
    }

    @Test
    void entityVersionListIsSortedAndGrowsAfterExtend() throws Exception {
        Seed seed = seedEntity();
        String extraDictionary = activeDictionary("basic.text." + suffix(), "STRING", 64, false, "INTERNAL");

        mvc.perform(get("/api/v1/entities/" + seed.entity() + "/versions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].version").value("1.0.0"));

        Object extended = call("apply", args("kind", "ENTITY", "payload", Map.of("code", seed.entity(),
                        "addFields", List.of(field(seed.entity() + ".extra", extraDictionary, false, "INTERNAL"))),
                "mode", "EXTEND", "message", "feat: add optional extra field"));
        assertThat(extended).isInstanceOf(ApplyResponse.class);

        mvc.perform(get("/api/v1/entities/" + seed.entity() + "/versions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].version").value("1.0.0"))
                .andExpect(jsonPath("$.items[1].version").value("1.1.0"));
    }

    @Test
    void materializationsListFiltersByApplication() throws Exception {
        Seed seed = seedEntity();
        publish(seed.entity());
        String application = "crm." + suffix();
        String target = "customer_" + suffix().replace("-", "");

        mvc.perform(post("/api/v1/materializations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("entityCode", seed.entity(), "entityVersion", "1.0.0",
                                "applicationCode", application, "targetKind", "TABLE", "targetName", target,
                                "fieldMappings", List.of(
                                        Map.of("fieldCode", seed.identityField(), "targetField", "id",
                                                "masking", "PARTIAL", "nullable", false)),
                                "omittedFields", List.of()))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/materializations").param("application", application))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].targetName").value(target))
                .andExpect(jsonPath("$.items[0].applicationCode").value(application))
                .andExpect(jsonPath("$.items[0].entityVersion").value("1.0.0"));
        mvc.perform(get("/api/v1/materializations").param("application", "absent." + suffix()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/v1/materializations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    void artifactsListReturnsCarriersPersistedByMap() throws Exception {
        Seed seed = seedEntity();
        publish(seed.entity());
        String application = "crm." + suffix();
        String target = "customer_" + suffix().replace("-", "");

        MvcResult mapped = mvc.perform(post("/api/v1/materializations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("entityCode", seed.entity(), "entityVersion", "1.0.0",
                                "applicationCode", application, "targetKind", "TABLE", "targetName", target,
                                "fieldMappings", List.of(
                                        Map.of("fieldCode", seed.identityField(), "targetField", "id",
                                                "masking", "PARTIAL", "nullable", false)),
                                "omittedFields", List.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.artifacts[0].contentHash").isNotEmpty())
                .andReturn();
        String hash = mapper.readValue(mapped.getResponse().getContentAsString(), MapResponse.class)
                .artifacts().get(0).contentHash();

        mvc.perform(get("/api/v1/artifacts").param("application", application))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].code").isNotEmpty())
                .andExpect(jsonPath("$.items[0].ref").value(application + "." + target))
                .andExpect(jsonPath("$.items[0].kind").value("TABLE"))
                .andExpect(jsonPath("$.items[0].contentHash").value(hash));
        mvc.perform(get("/api/v1/artifacts").param("application", "absent." + suffix()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void searchAcceptsQueryAndLegacyQConsistentlyWithMcp() throws Exception {
        Seed seed = seedEntity();

        SearchResponse byQuery = searchResponse(mvc.perform(get("/api/v1/search")
                        .param("query", seed.dictionary()).param("kinds", "DICTIONARY"))
                .andExpect(status().isOk()).andReturn());
        SearchResponse byLegacyQ = searchResponse(mvc.perform(get("/api/v1/search")
                        .param("q", seed.dictionary()).param("kinds", "DICTIONARY"))
                .andExpect(status().isOk()).andReturn());
        Object raw = call("search", args("query", seed.dictionary(), "kinds", List.of("DICTIONARY"),
                "limit", 10));
        assertThat(raw).isInstanceOf(SearchResponse.class);
        SearchResponse byMcp = (SearchResponse) raw;

        for (SearchResponse response : List.of(byQuery, byLegacyQ, byMcp)) {
            SearchHit hit = response.results().stream()
                    .filter(item -> item.code().equals(seed.dictionary())).findFirst().orElseThrow();
            assertThat(hit.usageCount()).isGreaterThan(0);
            assertThat(hit.code()).isEqualTo(seed.dictionary());
        }
        assertThat(byQuery.results()).isEqualTo(byMcp.results());
        assertThat(byLegacyQ.results()).isEqualTo(byMcp.results());
    }

    @Test
    void writeEndpointsReadModeAndMessageFromBodyAndDescribeExposesGovernanceFields() throws Exception {
        String code = "create.body." + suffix();
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("code", code);
        body.put("name", "客户");
        body.put("definition", "银行客户");
        body.put("aliases", List.of("client." + suffix()));
        body.put("domainCode", "retail");
        body.put("owner", "team-a");
        body.put("sensitivity", "CONFIDENTIAL");
        body.put("mode", "CREATE");
        body.put("message", "feat(customer): create with body metadata");

        mvc.perform(post("/api/v1/concepts").contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code));
        mvc.perform(get("/api/v1/concepts/" + code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aliases[0]").isNotEmpty())
                .andExpect(jsonPath("$.domainCode").value("retail"))
                .andExpect(jsonPath("$.owner").value("team-a"))
                .andExpect(jsonPath("$.sensitivity").value("CONFIDENTIAL"));

        Map<String, Object> nested = new java.util.LinkedHashMap<>();
        nested.put("payload", Map.of("code", code, "name", "客户", "definition", "银行客户"));
        nested.put("mode", "EXTEND");
        nested.put("message", "feat(customer): extend from body");
        mvc.perform(post("/api/v1/concepts").contentType(MediaType.APPLICATION_JSON).content(json(nested)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code));
    }

    private Object call(String tool, Map<String, Object> arguments) {
        return mcpTools.find(tool).orElseThrow().call(arguments);
    }

    private static Map<String, Object> args(Object... pairs) {
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            if (pairs[i + 1] != null) {
                out.put((String) pairs[i], pairs[i + 1]);
            }
        }
        return out;
    }

    private SearchResponse searchResponse(MvcResult result) throws Exception {
        return mapper.readValue(result.getResponse().getContentAsString(), SearchResponse.class);
    }

    @Test
    void s05_mcpBreakingApplyCreatesChangeRequestAndKeepsVersion() throws Exception {
        Seed seed = seedEntity();
        publish(seed.entity());

        Object raw = call("apply", args("kind", "ENTITY",
                "payload", Map.of("code", seed.entity(), "removeFields", List.of(seed.optionalField())),
                "mode", "EXTEND", "message", "fix(customer): remove nickname"));
        assertThat(raw).isInstanceOf(ApplyResponse.class);
        ApplyResponse result = (ApplyResponse) raw;

        assertThat(result.changeKind()).isEqualTo("BREAKING");
        assertThat(result.changeRequestId()).isNotBlank();
        assertThat(result.status()).isEqualTo("PENDING_APPROVAL");
        assertThat(result.version()).isEqualTo("1.0.0");

        mvc.perform(get("/api/v1/entities/" + seed.entity()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("1.0.0"));
    }

    @Test
    void mapGenerateAndImpactUseTheSameCasesThroughBothEntrypoints() throws Exception {
        Seed seed = seedEntity();
        publish(seed.entity());
        String application = "crm." + suffix();
        String target = "customer_" + suffix().replace("-", "");

        mvc.perform(post("/api/v1/materializations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("entityCode", seed.entity(), "entityVersion", "1.0.0",
                                "applicationCode", application, "targetKind", "TABLE", "targetName", target,
                                "fieldMappings", List.of(
                                        Map.of("fieldCode", seed.identityField(), "targetField", "id",
                                                "masking", "PARTIAL", "nullable", false),
                                        Map.of("fieldCode", seed.optionalField(), "targetField", "nickname",
                                                "masking", "PARTIAL", "nullable", true)),
                                "omittedFields", List.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.artifacts[0].kind").value("TABLE"))
                .andExpect(jsonPath("$.materializationId").isNotEmpty());

        GenerateRequestFields request = new GenerateRequestFields(seed.entity(), application, target);
        MvcResult rest = mvc.perform(post("/api/v1/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("entityCode", request.entityCode(), "entityVersion", "1.0.0",
                                "applicationCode", request.applicationCode(), "targetKind", "TABLE",
                                "targetName", request.targetName(), "format", "DDL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.files[0].name").isNotEmpty())
                .andReturn();
        GenerateResponse restGenerated = mapper.readValue(rest.getResponse().getContentAsString(),
                GenerateResponse.class);

        Object raw = call("generate", args("entityCode", seed.entity(), "entityVersion", "1.0.0",
                "applicationCode", application, "targetKind", "TABLE", "targetName", target, "format", "DDL"));
        assertThat(raw).isInstanceOf(GenerateResponse.class);
        GenerateResponse mcpGenerated = (GenerateResponse) raw;
        assertThat(mcpGenerated.modelRef()).isEqualTo(restGenerated.modelRef());
        assertThat(mcpGenerated.files().get(0).sha256()).isEqualTo(restGenerated.files().get(0).sha256());

        mvc.perform(get("/api/v1/impact")
                        .param("kind", "DICTIONARY").param("code", seed.dictionary()).param("change", "DEPRECATE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.impacts[0].field").value(seed.identityField()))
                .andExpect(jsonPath("$.impacts[0].severity").value("BREAKING"));
    }

    @Test
    void exportAndExportStatusUseTheSameExportUseCase() throws Exception {
        Object raw = call("export", args("type", "API_DOC", "format", "MARKDOWN"));
        assertThat(raw).isInstanceOf(Map.class);
        Map<?, ?> created = (Map<?, ?>) raw;
        String id = (String) created.get("id");
        assertThat(created.get("status")).isEqualTo("PENDING");

        String status = "PENDING";
        Map<?, ?> polled = Map.of();
        for (int attempt = 0; attempt < 100 && !status.equals("SUCCEEDED") && !status.equals("FAILED"); attempt++) {
            Thread.sleep(20);
            polled = (Map<?, ?>) call("export-status", args("id", id));
            status = (String) polled.get("status");
        }
        assertThat(status).isEqualTo("SUCCEEDED");
        assertThat(polled.get("fileName")).asString().endsWith("-api-doc.md");

        Object invalid = call("export", args("type", "DDL", "format", "SQL", "dialect", "NOPE"));
        assertThat(invalid).isInstanceOf(cn.org.openbanking.dcc.client.ToolError.class)
                .extracting("code").isEqualTo("VALIDATION_FAILED");
        Object baselineRejected = call("export", args("type", "API_DOC", "format", "MARKDOWN",
                "baseline", true));
        assertThat(baselineRejected).isInstanceOf(cn.org.openbanking.dcc.client.ToolError.class)
                .extracting("code").isEqualTo("VALIDATION_FAILED");
        assertThat(call("export-status", args("id", UUID.randomUUID().toString())))
                .isInstanceOf(cn.org.openbanking.dcc.client.ToolError.class)
                .extracting("code").isEqualTo("NOT_FOUND");
    }

    @Test
    void driftThroughRestAndMcpUsesTheSameUseCase() throws Exception {
        Seed seed = seedEntity();
        publish(seed.entity());
        String application = "crm." + suffix();
        String target = "customer_" + suffix().replace("-", "");

        mvc.perform(post("/api/v1/materializations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("entityCode", seed.entity(), "entityVersion", "1.0.0",
                                "applicationCode", application, "targetKind", "TABLE", "targetName", target,
                                "fieldMappings", List.of(Map.of("fieldCode", seed.identityField(),
                                        "targetField", "id", "masking", "PARTIAL", "nullable", false)),
                                "omittedFields", List.of()))))
                .andExpect(status().isOk());
        jdbc.update("update artifact set content_hash = 'sha256:tampered' where ref = ?",
                application + "." + target);

        MvcResult rest = mvc.perform(post("/api/v1/drift")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("applicationCode", application))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.findings[0].kind").value("HASH_MISMATCH"))
                .andExpect(jsonPath("$.findings[0].ref").value(application + "." + target))
                .andExpect(jsonPath("$.findings[0].severity").value("ERROR"))
                .andExpect(jsonPath("$.findings[0].actual").value("sha256:tampered"))
                .andReturn();
        DriftResponse restBody = mapper.readValue(rest.getResponse().getContentAsString(), DriftResponse.class);

        Object raw = call("drift", args("applicationCode", application));
        assertThat(raw).isInstanceOf(DriftResponse.class);
        assertThat(((DriftResponse) raw).findings()).isEqualTo(restBody.findings());
    }

    @Test
    void errorQualityRuleBlocksGenerateAndWarnRuleAllowsIt() throws Exception {
        String id = suffix();
        String concept = activeConcept();
        String mobile = activeDictionary("phone.mobile." + id, "STRING", 64, true, "CONFIDENTIAL");
        String entity = "customer.quality." + id;
        String field = entity + ".mobile";
        mvc.perform(post("/api/v1/entities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(entity(entity, concept, List.of(
                                field(field, mobile, true, "CONFIDENTIAL"))))))
                .andExpect(status().isCreated());
        publish(entity);

        String application = "quality." + id;
        String target = "customer_quality_" + id;
        mvc.perform(post("/api/v1/materializations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("entityCode", entity, "entityVersion", "1.0.0",
                                "applicationCode", application, "targetKind", "TABLE", "targetName", target,
                                "fieldMappings", List.of(Map.of("fieldCode", field, "targetField", "mobile",
                                        "masking", "PARTIAL", "nullable", false)),
                                "omittedFields", List.of()))))
                .andExpect(status().isOk());

        String ruleCode = "rule.length." + id;
        Map<String, Object> generate = Map.of("entityCode", entity, "entityVersion", "1.0.0",
                "applicationCode", application, "targetKind", "TABLE", "targetName", target, "format", "DDL");
        String errorRuleId = createQualityRule(ruleCode, field, "ERROR");

        mvc.perform(post("/api/v1/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(generate)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.violations[0].code").value(ruleCode))
                .andExpect(jsonPath("$.details.violations[0].field").value(field))
                .andExpect(jsonPath("$.details.violations[0].severity").value("ERROR"));

        mvc.perform(delete("/api/v1/quality-rules/{id}", errorRuleId))
                .andExpect(status().isNoContent());
        createQualityRule(ruleCode, field, "WARN");

        mvc.perform(post("/api/v1/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(generate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.files[0].name").isNotEmpty());
    }

    @Test
    void publishUnknownCodeReturnsNotFoundForEveryKind() throws Exception {
        String unknown = "missing." + suffix();
        for (String kind : List.of("concepts", "dictionaries", "entities")) {
            mvc.perform(post("/api/v1/" + kind + "/{code}/publish", unknown))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }
    }

    @Test
    void publishingAnAlreadyActiveObjectIsValidationFailed() throws Exception {
        String concept = activeConcept();
        mvc.perform(post("/api/v1/concepts/{code}/publish", concept))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.violations[0]").value("status"));

        String dictionary = activeDictionary("phone.mobile." + suffix(), "STRING", 32, true, "INTERNAL");
        mvc.perform(post("/api/v1/dictionaries/{code}/publish", dictionary))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.violations[0]").value("status"));

        Seed seed = seedEntity();
        publish(seed.entity());
        mvc.perform(post("/api/v1/entities/{code}/publish", seed.entity()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.violations[0]").value("status"));
    }

    private String createQualityRule(String code, String field, String severity) throws Exception {
        MvcResult created = mvc.perform(post("/api/v1/quality-rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "scope", "FIELD", "target", field,
                                "type", "LENGTH", "severity", severity, "params", Map.of("max", 8)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.severity").value(severity))
                .andReturn();
        return mapper.readTree(created.getResponse().getContentAsString()).get("id").asText();
    }

    private void publish(String entityCode) throws Exception {
        mvc.perform(post("/api/v1/entities/{code}/publish", entityCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(entityCode))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    private Seed seedEntity() throws Exception {
        String id = suffix();
        String concept = activeConcept();
        String dictionary = activeDictionary("phone.mobile." + id, "STRING", 32, true, "CONFIDENTIAL");
        String textDictionary = activeDictionary("basic.text." + id, "STRING", 64, false, "PUBLIC");
        String entity = "customer." + id;
        String identityField = entity + ".id";
        String optionalField = entity + ".nickname";

        mvc.perform(post("/api/v1/entities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(entity(entity, concept, List.of(
                                field(identityField, dictionary, true, "CONFIDENTIAL"),
                                field(optionalField, textDictionary, false, "INTERNAL"))))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/entities/" + entity));
        return new Seed(dictionary, entity, identityField, optionalField);
    }

    private String activeConcept() throws Exception {
        String code = "customer.concept." + suffix();
        mvc.perform(post("/api/v1/concepts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "客户", "definition", "银行客户"))))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/concepts/{code}/publish", code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        return code;
    }

    private String activeDictionary(String code, String dataType, Integer length, boolean required,
                                    String sensitivity) throws Exception {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("code", code);
        payload.put("name", "手机号");
        payload.put("dataType", dataType);
        if (length != null) {
            payload.put("length", length);
        }
        payload.put("required", required);
        payload.put("sensitivity", sensitivity);
        mvc.perform(post("/api/v1/dictionaries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/dictionaries/{code}/publish", code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        return code;
    }

    private static Map<String, Object> entity(String code, String concept, List<Map<String, Object>> fields) {
        return Map.of("code", code, "conceptCode", concept, "name", "客户实体", "fields", fields);
    }

    private static Map<String, Object> field(String code, String dictionary, boolean required, String sensitivity) {
        return Map.of("code", code, "name", code, "dictionaryCode", dictionary,
                "required", required, "identity", required, "sensitivity", sensitivity);
    }

    private String json(Object value) throws Exception {
        return mapper.writeValueAsString(value);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private record Seed(String dictionary, String entity, String identityField, String optionalField) {
    }

    private record GenerateRequestFields(String entityCode, String applicationCode, String targetName) {
    }
}
