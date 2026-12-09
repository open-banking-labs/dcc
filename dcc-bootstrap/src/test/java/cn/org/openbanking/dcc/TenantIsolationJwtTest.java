package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.adapter.web.TraceIdFilter;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP-level tenant isolation and plan quota enforcement with real JWT security filters. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "dcc.security.mode=jwt",
        "dcc.security.jwt.secret=0123456789abcdef0123456789abcdef",
        "dcc.security.jwt.issuer=dcc-auth-test"
})
@ActiveProfiles("test")
class TenantIsolationJwtTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";
    private static final String ISSUER = "dcc-auth-test";
    private static final UUID TENANT_A = UUID.fromString(DccApplication.DEFAULT_TENANT_ID);
    private static final String[] ALL_ROLES = {"DCC_ADMIN", "DCC_WRITER", "DCC_READER"};

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy springSecurityFilterChain;

    @Autowired
    private TraceIdFilter traceIdFilter;

    @Autowired
    private TenantStatusFilter tenantStatusFilter;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JsonMapper mapper;

    private MockMvc mvc;

    @BeforeEach
    void setUpMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(traceIdFilter, springSecurityFilterChain, tenantStatusFilter)
                .build();
    }

    @Test
    void secondEntityBeyondPlanLimitReturns429QuotaExceeded() throws Exception {
        String planCode = "plan.quota." + suffix();
        jdbc.update("insert into plan (code, name, max_entities, max_calls_per_month, monthly_price_cents) "
                + "values (?, 'Quota plan', 1, 10000, 0)", planCode);
        String auth = bearer(token(createTenant(planCode), ALL_ROLES));

        String id = suffix();
        String concept = "concept.quota." + id;
        String dictionary = "dictionary.quota." + id;
        postJson(auth, "/api/v1/concepts",
                Map.of("code", concept, "name", "客户", "definition", "银行客户"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/concepts/{code}/publish", concept)
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk());
        postJson(auth, "/api/v1/dictionaries", Map.of("code", dictionary, "name", "手机号",
                "dataType", "STRING", "length", 32, "required", true, "sensitivity", "INTERNAL"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/dictionaries/{code}/publish", dictionary)
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk());

        postJson(auth, "/api/v1/entities", entity("customer.quota.a." + id, concept, dictionary))
                .andExpect(status().isCreated());
        postJson(auth, "/api/v1/entities", entity("customer.quota.b." + id, concept, dictionary))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("QUOTA_EXCEEDED"));
    }

    @Test
    void exportJobsAreIsolatedBetweenTenants() throws Exception {
        String authA = bearer(token(TENANT_A, ALL_ROLES));
        String authB = bearer(token(createTenant("free"), ALL_ROLES));

        String jobA = createExport(authA);
        String jobB = createExport(authB);
        assertThat(jobA).isNotEqualTo(jobB);

        // A job id is not a capability: another tenant must see NOT_FOUND, never the job body or 403.
        mvc.perform(get("/api/v1/exports/{id}", jobA).header(HttpHeaders.AUTHORIZATION, authB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(get("/api/v1/exports/{id}", jobB).header(HttpHeaders.AUTHORIZATION, authA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        assertThat(exportIds(authA)).contains(jobA).doesNotContain(jobB);
        assertThat(exportIds(authB)).contains(jobB).doesNotContain(jobA);
    }

    private UUID createTenant(String planCode) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into tenant (id, code, name, status, plan_code) values (?, ?, ?, 'ACTIVE', ?)",
                id, "tenant." + id, "Isolation tenant", planCode);
        return id;
    }

    private ResultActions postJson(String auth, String path, Object body) throws Exception {
        return mvc.perform(post(path)
                .header(HttpHeaders.AUTHORIZATION, auth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(body)));
    }

    private String createExport(String auth) throws Exception {
        MvcResult created = mvc.perform(post("/api/v1/exports")
                        .header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "API_DOC", "format", "MARKDOWN"))))
                .andExpect(status().isAccepted())
                .andReturn();
        return mapper.readTree(created.getResponse().getContentAsString()).get("exportId").asText();
    }

    private List<String> exportIds(String auth) throws Exception {
        MvcResult listed = mvc.perform(get("/api/v1/exports")
                        .header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = mapper.readTree(listed.getResponse().getContentAsString());
        return body.findValuesAsString("exportId");
    }

    private static Map<String, Object> entity(String code, String concept, String dictionary) {
        String identity = code + ".id";
        return Map.of("code", code, "conceptCode", concept, "name", "客户实体",
                "fields", List.of(Map.of("code", identity, "name", identity, "dictionaryCode", dictionary,
                        "required", true, "identity", true, "sensitivity", "INTERNAL")));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String token(UUID tenantId, String... roles) throws JOSEException {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("isolation-test")
                .issuer(ISSUER)
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .claim("tenant_id", tenantId.toString())
                .claim("roles", List.of(roles))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        return jwt.serialize();
    }

    private String json(Object value) throws Exception {
        return mapper.writeValueAsString(value);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
