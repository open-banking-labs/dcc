package cn.org.openbanking.dcc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.AfterEach;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Platform-plane metering and tenant suspension through the real Spring context. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class MeteringAndTenantStatusIntegrationTest {

    private static final String TENANT_CODE = "default";
    private static final UUID TENANT_ID = UUID.fromString(DccApplication.DEFAULT_TENANT_ID);

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JsonMapper mapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TenantStatusFilter tenantStatusFilter;

    private MockMvc mvc;

    @BeforeEach
    void setUpMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(tenantStatusFilter)
                .build();
    }

    @AfterEach
    void restoreTenant() {
        jdbc.update("update tenant set status = 'ACTIVE' where id = ?", TENANT_ID);
    }

    @Test
    void twoSuccessfulAppliesAccumulateApplyUsage() throws Exception {
        Usage before = usage();
        String suffix = suffix();

        createConcept("concept.metering.a." + suffix);
        createConcept("concept.metering.b." + suffix);

        Usage after = usage();
        assertThat(after.apply() - before.apply()).isEqualTo(2);
        assertThat(after.map()).isEqualTo(before.map());
        assertThat(after.generate()).isEqualTo(before.generate());
        assertThat(after.export()).isEqualTo(before.export());
    }

    @Test
    void mapGenerateAndExportEachRecordOneCall() throws Exception {
        Seed seed = seedPublishedEntity();
        String application = "metering." + suffix();
        String target = "customer_" + suffix().replace("-", "");
        Usage before = usage();

        mvc.perform(post("/api/v1/materializations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("entityCode", seed.entity(), "entityVersion", "1.0.0",
                                "applicationCode", application, "targetKind", "TABLE", "targetName", target,
                                "fieldMappings", List.of(Map.of("fieldCode", seed.identityField(),
                                        "targetField", "id", "masking", "PARTIAL", "nullable", false)),
                                "omittedFields", List.of()))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("entityCode", seed.entity(), "entityVersion", "1.0.0",
                                "applicationCode", application, "targetKind", "TABLE", "targetName", target,
                                "format", "DDL"))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "API_DOC", "format", "MARKDOWN"))))
                .andExpect(status().isAccepted());

        Usage after = usage();
        assertThat(after.map() - before.map()).isEqualTo(1);
        assertThat(after.generate() - before.generate()).isEqualTo(1);
        assertThat(after.export() - before.export()).isEqualTo(1);
        assertThat(after.apply()).isEqualTo(before.apply());
    }

    @Test
    void failedWritesDoNotIncreaseUsage() throws Exception {
        String code = "concept.metering.failed." + suffix();
        createConcept(code);
        Usage before = usage();

        mvc.perform(post("/api/v1/concepts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "客户", "definition", "重复创建"))))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "API_DOC", "format", "XLSX"))))
                .andExpect(status().isBadRequest());

        assertThat(usage()).isEqualTo(before);
    }

    @Test
    void suspendedTenantIsForbiddenAndRestoredTenantIsServedAgain() throws Exception {
        try {
            jdbc.update("update tenant set status = 'SUSPENDED' where id = ?", TENANT_ID);

            mvc.perform(get("/api/v1/concepts"))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.code").value("TENANT_INACTIVE"));
            // Health checks stay reachable so orchestrators can still probe the application.
            mvc.perform(get("/actuator/health"))
                    .andExpect(status().isOk());
        } finally {
            jdbc.update("update tenant set status = 'ACTIVE' where id = ?", TENANT_ID);
        }

        mvc.perform(get("/api/v1/concepts"))
                .andExpect(status().isOk());
    }

    private Usage usage() throws Exception {
        MvcResult result = mvc.perform(get("/api/admin/tenants/{code}/usage", TENANT_CODE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.apply").isNumber())
                .andExpect(jsonPath("$.map").isNumber())
                .andExpect(jsonPath("$.generate").isNumber())
                .andExpect(jsonPath("$.export").isNumber())
                .andReturn();
        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        return new Usage(body.get("apply").asInt(), body.get("map").asInt(),
                body.get("generate").asInt(), body.get("export").asInt());
    }

    private void createConcept(String code) throws Exception {
        mvc.perform(post("/api/v1/concepts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "客户", "definition", "银行客户"))))
                .andExpect(status().isCreated());
    }

    private Seed seedPublishedEntity() throws Exception {
        String suffix = suffix();
        String concept = "concept.metering." + suffix;
        String dictionary = "dictionary.metering." + suffix;
        String entity = "entity.metering." + suffix;
        String identityField = entity + ".id";

        createConcept(concept);
        jdbc.update("update concept set status = 'ACTIVE' where code = ?", concept);

        mvc.perform(post("/api/v1/dictionaries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", dictionary, "name", "手机号", "dataType", "STRING",
                                "length", 32, "required", true, "sensitivity", "INTERNAL"))))
                .andExpect(status().isCreated());
        jdbc.update("update dictionary_item set status = 'ACTIVE' where code = ?", dictionary);

        mvc.perform(post("/api/v1/entities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", entity, "conceptCode", concept, "name", "客户实体",
                                "fields", List.of(Map.of("code", identityField, "name", identityField,
                                        "dictionaryCode", dictionary, "required", true, "identity", true,
                                        "sensitivity", "INTERNAL"))))))
                .andExpect(status().isCreated());

        jdbc.update("update logical_entity set status = 'ACTIVE' where code = ?", entity);
        jdbc.update("update logical_entity_version set status = 'ACTIVE', "
                + "content = replace(content, '\"status\":\"DRAFT\"', '\"status\":\"ACTIVE\"') "
                + "where entity_id = (select id from logical_entity where code = ?)", entity);
        return new Seed(entity, identityField);
    }

    private String json(Object value) throws Exception {
        return mapper.writeValueAsString(value);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private record Seed(String entity, String identityField) {
    }

    private record Usage(int apply, int map, int generate, int export) {
    }
}
