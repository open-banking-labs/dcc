package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.adapter.mcp.DccTools;
import cn.org.openbanking.dcc.client.ApplyResponse;
import cn.org.openbanking.dcc.client.GenerateResponse;
import cn.org.openbanking.dcc.client.SearchResponse;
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
    private DccTools tools;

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
                        .param("q", "手机号")
                        .param("kinds", "DICTIONARY")
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andReturn();
        SearchResponse restBody = mapper.readValue(rest.getResponse().getContentAsString(), SearchResponse.class);
        SearchResponse.SearchHit restHit = restBody.results().stream()
                .filter(hit -> hit.code().equals(seed.dictionary()))
                .findFirst().orElseThrow();

        Object raw = tools.search("手机号", List.of("DICTIONARY"), 10);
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
    void s05_mcpBreakingApplyCreatesChangeRequestAndKeepsVersion() throws Exception {
        Seed seed = seedEntity();
        publish(seed.entity());

        Object raw = tools.apply("ENTITY",
                Map.of("code", seed.entity(), "removeFields", List.of(seed.optionalField())),
                "EXTEND", "fix(customer): remove nickname");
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

        Object raw = tools.generate(seed.entity(), "1.0.0", application, "TABLE", target, "DDL");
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

    private void publish(String entityCode) {
        jdbc.update("update logical_entity set status = 'ACTIVE' where code = ?", entityCode);
        jdbc.update("update logical_entity_version set status = 'ACTIVE', "
                + "content = replace(content, '\"status\":\"DRAFT\"', '\"status\":\"ACTIVE\"') "
                + "where entity_id = (select id from logical_entity where code = ?)", entityCode);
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
        jdbc.update("update concept set status = 'ACTIVE' where code = ?", code);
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
        jdbc.update("update dictionary_item set status = 'ACTIVE' where code = ?", code);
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
