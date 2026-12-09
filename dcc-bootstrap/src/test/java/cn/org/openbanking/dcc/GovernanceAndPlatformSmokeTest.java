package cn.org.openbanking.dcc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import cn.org.openbanking.dcc.app.platform.FakePaymentGateway;
import cn.org.openbanking.dcc.app.platform.PaymentGateway;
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

    @Autowired
    private PaymentGateway paymentGateway;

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

    @Test
    void payInvoiceEndpointIsIdempotentAndRejectsUnknownId() throws Exception {
        String code = "tenant.pay." + suffix();
        createTenant(code, "pro");
        String id = generateInvoice(code, "2026-11");

        mvc.perform(post("/api/admin/tenants/{code}/invoices/{id}/pay", code, id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("PAID"));
        mvc.perform(post("/api/admin/tenants/{code}/invoices/{id}/pay", code, id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));
        mvc.perform(post("/api/admin/tenants/{code}/invoices/{id}/pay", code, UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void payZeroAmountInvoiceReturnsValidationDetails() throws Exception {
        String code = "tenant.zero." + suffix();
        createTenant(code, "free");
        String id = generateInvoice(code, "2026-10");
        assertThat(mapper.readTree(mvc.perform(get("/api/admin/tenants/{code}/invoices", code))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get(0).get("totalCents").asLong()).isZero();

        mvc.perform(post("/api/admin/tenants/{code}/invoices/{id}/pay", code, id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.providerRef").isNotEmpty())
                .andExpect(jsonPath("$.details.message").isNotEmpty());
    }

    @Test
    void regeneratingPaidInvoiceKeepsPaidStatus() throws Exception {
        String code = "tenant.paid.regen." + suffix();
        createTenant(code, "pro");
        String id = generateInvoice(code, "2026-09");
        mvc.perform(post("/api/admin/tenants/{code}/invoices/{id}/pay", code, id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));

        mvc.perform(post("/api/admin/tenants/{code}/invoices", code).param("period", "2026-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.totalCents").value(9900));

        mvc.perform(post("/api/admin/tenants/{code}/invoices/{id}/pay", code, id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));
    }

    @Test
    void fakePaymentGatewayIsTheOnlyGatewayBean() {
        assertThat(paymentGateway).isInstanceOf(FakePaymentGateway.class);
        assertThat(context.getBeansOfType(PaymentGateway.class)).hasSize(1);
    }

    private void createTenant(String code, String planCode) throws Exception {
        mvc.perform(post("/api/admin/tenants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", code, "name", "支付租户", "planCode", planCode))))
                .andExpect(status().isCreated());
    }

    private String generateInvoice(String code, String period) throws Exception {
        String body = mvc.perform(post("/api/admin/tenants/{code}/invoices", code).param("period", period))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ISSUED"))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("id").asText();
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
