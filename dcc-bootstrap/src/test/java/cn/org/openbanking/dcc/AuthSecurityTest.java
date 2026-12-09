package cn.org.openbanking.dcc;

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
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** JWT mode with real security filters: authn, authz and tenant claim resolution. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "dcc.security.mode=jwt",
        "dcc.security.jwt.secret=0123456789abcdef0123456789abcdef"
})
@ActiveProfiles("test")
class AuthSecurityTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";
    private static final String TENANT = DccApplication.DEFAULT_TENANT_ID;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy springSecurityFilterChain;

    private MockMvc mvc;

    @BeforeEach
    void setUpMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    void noTokenReturns401Json() throws Exception {
        mvc.perform(get("/api/v1/concepts"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void readerCanListConceptsButCannotCreate() throws Exception {
        mvc.perform(get("/api/v1/concepts")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(TENANT, "DCC_READER"))))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/concepts")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(TENANT, "DCC_READER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conceptBody("concept.auth." + suffix())))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void writerCanCreateConcept() throws Exception {
        String code = "concept.auth." + suffix();
        mvc.perform(post("/api/v1/concepts")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(TENANT, "DCC_WRITER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conceptBody(code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void adminPlaneRequiresAdminAuthority() throws Exception {
        mvc.perform(get("/api/admin/tenants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(TENANT, "DCC_ADMIN"))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/admin/tenants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(TENANT, "DCC_READER"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void missingTenantClaimIsForbidden() throws Exception {
        mvc.perform(get("/api/v1/concepts")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(null, "DCC_READER"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String token(String tenantId, String... roles) throws JOSEException {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .subject("auth-test")
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .claim("roles", List.of(roles));
        if (tenantId != null) {
            claims.claim("tenant_id", tenantId);
        }
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims.build());
        jwt.sign(new MACSigner(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        return jwt.serialize();
    }

    private static String conceptBody(String code) {
        return """
                {"code":"%s","name":"客户","definition":"银行客户","aliases":["%s-alias"]}
                """.formatted(code, code);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
