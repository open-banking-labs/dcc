package cn.org.openbanking.dcc;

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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP semantics for unmapped, duplicate and malformed requests through the real Spring context. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class ErrorSemanticsTest {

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
    void unknownRouteReturns404NotFoundInsteadOf500() throws Exception {
        mvc.perform(get("/api/v1/no-such"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void duplicateTenantCodeReturns409CodeDuplicateWithoutSqlDetails() throws Exception {
        String code = "tenant.error." + suffix();
        String body = json(Map.of("code", code, "name", "重复租户", "planCode", "free"));

        mvc.perform(post("/api/admin/tenants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        MvcResult duplicate = mvc.perform(post("/api/admin/tenants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CODE_DUPLICATE"))
                .andExpect(jsonPath("$.details").isMap())
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andReturn();

        String response = duplicate.getResponse().getContentAsString();
        assertThat(response).doesNotContain("insert into", "INSERT INTO", "tenant (", "ux_tenant");
    }

    @Test
    void materializationWithoutTargetKindReturns400ValidationFailed() throws Exception {
        mvc.perform(post("/api/v1/materializations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "entityCode", "customer.missing.target",
                                "entityVersion", "1.0.0",
                                "applicationCode", "crm.missing.target",
                                "targetName", "customer_missing_target",
                                "fieldMappings", List.of()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.violations[0]").value("targetKind"));
    }

    private String json(Object value) throws Exception {
        return mapper.writeValueAsString(value);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
