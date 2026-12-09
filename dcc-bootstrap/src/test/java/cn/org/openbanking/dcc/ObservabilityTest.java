package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.adapter.web.TraceIdFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Trace propagation, actuator exposure and MDC lifecycle through the real Spring context. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class ObservabilityTest {

    private static final String TRACE_ID_HEADER = "X-Trace-Id";
    private static final String MDC_KEY = "traceId";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private Environment environment;

    @Autowired
    private TraceIdFilter traceIdFilter;

    private MockMvc mvc;

    @BeforeEach
    void setUpMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(traceIdFilter).build();
    }

    @AfterEach
    void clearMdc() {
        MDC.remove(MDC_KEY);
    }

    @Test
    void filterRunsWithHighestPrecedence() {
        assertThat(traceIdFilter.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
    }

    @Test
    void consoleLogPatternIncludesTraceId() {
        assertThat(environment.getProperty("logging.pattern.console")).contains("%X{traceId}");
    }

    @Test
    void generatesTraceIdWhenHeaderIsMissing() throws Exception {
        MvcResult result = mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists(TRACE_ID_HEADER))
                .andReturn();

        String traceId = result.getResponse().getHeader(TRACE_ID_HEADER);
        assertThat(traceId).isNotBlank();
        assertThat(UUID.fromString(traceId)).isNotNull();
        assertThat(MDC.get(MDC_KEY)).isNull();
    }

    @Test
    void reusesIncomingTraceId() throws Exception {
        String incoming = "trace-" + UUID.randomUUID();

        mvc.perform(get("/actuator/health").header(TRACE_ID_HEADER, incoming))
                .andExpect(status().isOk())
                .andExpect(header().string(TRACE_ID_HEADER, incoming));

        assertThat(MDC.get(MDC_KEY)).isNull();
    }

    @Test
    void invalidTraceIdIsReplacedWithSafeGeneratedId() throws Exception {
        String incoming = "bad trace id!\n";

        MvcResult result = mvc.perform(get("/actuator/health").header(TRACE_ID_HEADER, incoming))
                .andExpect(status().isOk())
                .andReturn();

        String traceId = result.getResponse().getHeader(TRACE_ID_HEADER);
        assertThat(traceId).matches("[A-Za-z0-9._-]{8,64}").isNotEqualTo(incoming);
        assertThat(UUID.fromString(traceId)).isNotNull();
        assertThat(MDC.get(MDC_KEY)).isNull();
    }

    @Test
    void errorBodyTraceIdMatchesResponseHeader() throws Exception {
        String incoming = "trace-error-" + UUID.randomUUID();

        MvcResult result = mvc.perform(get("/api/v1/exports/" + UUID.randomUUID() + "/file")
                        .header(TRACE_ID_HEADER, incoming))
                .andExpect(status().isNotFound())
                .andExpect(header().string(TRACE_ID_HEADER, incoming))
                .andExpect(jsonPath("$.traceId").value(incoming))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).contains(incoming);
        assertThat(MDC.get(MDC_KEY)).isNull();
    }

    @Test
    void prometheusEndpointIsExposed() throws Exception {
        assertThat(environment.getProperty("management.endpoints.web.exposure.include"))
                .contains("prometheus");

        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_")));
    }
}
