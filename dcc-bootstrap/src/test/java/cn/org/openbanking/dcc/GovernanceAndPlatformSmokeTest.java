package cn.org.openbanking.dcc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** S-05 governance and S-01 platform REST smoke tests through the real Spring context. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class GovernanceAndPlatformSmokeTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JsonMapper mapper;

    private MockMvc mvc;

    @BeforeEach
    void setUpMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void s05_qualityRuleCreateThenListContainsIt() throws Exception {
        String code = "rule." + suffix();

        mvc.perform(post("/api/v1/quality-rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "scope", "ENTITY", "target", "customer",
                                "type", "LENGTH", "severity", "ERROR", "params", Map.of("max", 32)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.severity").value("ERROR"))
                .andExpect(jsonPath("$.expression").value("max=32"));

        MvcResult listed = mvc.perform(get("/api/v1/quality-rules"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readArray(listed).findValuesAsString("code")).contains(code);
    }

    @Test
    void s01_tenantCreateThenListContainsIt() throws Exception {
        String code = "tenant." + suffix();

        mvc.perform(post("/api/admin/tenants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "测试租户", "planCode", "free"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.planCode").value("free"));

        MvcResult listed = mvc.perform(get("/api/admin/tenants"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(readArray(listed).findValuesAsString("code")).contains(code);
    }

    private JsonNode readArray(MvcResult result) throws Exception {
        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.isArray()).isTrue();
        return body;
    }

    private String json(Object value) throws Exception {
        return mapper.writeValueAsString(value);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
