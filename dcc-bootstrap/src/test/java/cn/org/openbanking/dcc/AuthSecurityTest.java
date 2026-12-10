package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.adapter.web.GovernanceController;
import cn.org.openbanking.dcc.adapter.web.TraceIdFilter;
import cn.org.openbanking.dcc.app.governance.ChangeRequestUseCase;
import cn.org.openbanking.dcc.app.governance.QualityRuleUseCase;
import cn.org.openbanking.dcc.client.DecisionRequest;
import cn.org.openbanking.dcc.domain.governance.ChangeRequest;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestStatus;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcctest.JwtDecoderOnlyConfiguration;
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
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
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
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** JWT mode with real security filters: authn, authz and tenant claim resolution. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "dcc.security.mode=jwt",
        "dcc.security.jwt.secret=0123456789abcdef0123456789abcdef",
        "dcc.security.jwt.issuer=dcc-auth-test"
})
@ActiveProfiles("test")
class AuthSecurityTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";
    private static final String ISSUER = "dcc-auth-test";
    private static final String TENANT = DccApplication.DEFAULT_TENANT_ID;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy springSecurityFilterChain;

    @Autowired
    private TraceIdFilter traceIdFilter;

    private MockMvc mvc;

    @BeforeEach
    void setUpMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(traceIdFilter, springSecurityFilterChain)
                .build();
    }

    @Test
    void noTokenReturns401Json() throws Exception {
        mvc.perform(get("/api/v1/concepts"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.details").isMap())
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void securityErrorTraceIdMatchesResponseHeader() throws Exception {
        String incoming = "trace-auth-" + UUID.randomUUID();

        mvc.perform(get("/api/v1/concepts").header("X-Trace-Id", incoming))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Trace-Id", incoming))
                .andExpect(jsonPath("$.traceId").value(incoming));
    }

    @Test
    void unknownExtensionlessRouteIsNotPublicInJwtMode() throws Exception {
        mvc.perform(get("/admin-secret"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void migrationHistorySpaRouteIsPublicInJwtMode() throws Exception {
        mvc.perform(get("/ddl-scripts"))
                .andExpect(status().isOk());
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
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.details").isMap())
                .andExpect(jsonPath("$.traceId").isNotEmpty());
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
    void writerCannotApproveChangeRequest() throws Exception {
        mvc.perform(post("/api/v1/change-requests/{id}/approve", UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(TENANT, "DCC_WRITER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminApprovePassesSecurityLayer() throws Exception {
        mvc.perform(post("/api/v1/change-requests/{id}/approve", UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(TENANT, "DCC_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decisionBody()))
                .andExpect(status().isNotFound());
    }

    @Test
    void tokenWithoutExpirationIsRejected() throws Exception {
        mvc.perform(get("/api/v1/concepts")
                        .header(HttpHeaders.AUTHORIZATION, bearer(signed(
                                claims -> claims.claim("iss", ISSUER), TENANT, "DCC_READER"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenWithWrongIssuerIsRejected() throws Exception {
        mvc.perform(get("/api/v1/concepts")
                        .header(HttpHeaders.AUTHORIZATION, bearer(signed(
                                claims -> claims.claim("iss", "other-issuer")
                                        .expirationTime(Date.from(Instant.now().plusSeconds(300))),
                                TENANT, "DCC_READER"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void approvalUsesAuthenticatedActorInsteadOfRequestBody() {
        UUID id = UUID.randomUUID();
        ChangeRequestUseCase changes = mock(ChangeRequestUseCase.class);
        when(changes.approve(id, "auth-test", "note")).thenReturn(pendingRequest(id));
        GovernanceController controller = new GovernanceController(mock(QualityRuleUseCase.class), changes);
        Authentication admin = new UsernamePasswordAuthenticationToken("auth-test", "n/a",
                List.of(new SimpleGrantedAuthority("DCC_ADMIN")));

        controller.approve(id, new DecisionRequest("spoofed", "note"), admin);

        verify(changes).approve(id, "auth-test", "note");
        verify(changes, never()).approve(id, "spoofed", "note");
    }

    @Test
    void devApprovalFallsBackToDevActor() {
        UUID id = UUID.randomUUID();
        ChangeRequestUseCase changes = mock(ChangeRequestUseCase.class);
        when(changes.approve(id, "dev", "note")).thenReturn(pendingRequest(id));
        GovernanceController controller = new GovernanceController(mock(QualityRuleUseCase.class), changes);
        Authentication anonymous = new AnonymousAuthenticationToken("key", "anonymousUser",
                List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")));

        controller.approve(id, new DecisionRequest("spoofed", "note"), null);
        controller.approve(id, new DecisionRequest("spoofed", "note"), anonymous);

        verify(changes, times(2)).approve(id, "dev", "note");
    }

    @Test
    void shortJwtSecretFailsContextStartup() {
        new ApplicationContextRunner()
                .withUserConfiguration(JwtDecoderOnlyConfiguration.class)
                .withPropertyValues("dcc.security.jwt.secret=short")
                .run(context -> assertThat(context.getStartupFailure())
                        .isNotNull()
                        .hasRootCauseInstanceOf(IllegalStateException.class)
                        .getRootCause()
                        .hasMessageContaining("at least 32 bytes"));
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
        return signed(claims -> claims.claim("iss", ISSUER)
                        .expirationTime(Date.from(Instant.now().plusSeconds(300))),
                tenantId, roles);
    }

    private static String signed(UnaryOperator<JWTClaimsSet.Builder> customize, String tenantId,
                                 String... roles) throws JOSEException {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .subject("auth-test")
                .claim("roles", List.of(roles));
        if (tenantId != null) {
            claims.claim("tenant_id", tenantId);
        }
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), customize.apply(claims).build());
        jwt.sign(new MACSigner(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        return jwt.serialize();
    }

    private static String decisionBody() {
        return "{\"actor\":\"spoofed\",\"note\":\"note\"}";
    }

    private static ChangeRequest pendingRequest(UUID id) {
        return ChangeRequest.restore(id, new Code("customer.actor"), "ENTITY", "BREAKING",
                Map.of("op", "ADD_FIELD"), ChangeRequestStatus.PENDING, "agent", Instant.now(),
                null, null, null);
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
