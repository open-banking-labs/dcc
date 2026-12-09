package cn.org.openbanking.dcc;

import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A full export queue must return 429 and must never leave the persisted job PENDING. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@Import(ExportQueueFullRestTest.RejectingExecutorConfiguration.class)
class ExportQueueFullRestTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JsonMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void rejectedCreateReturns429AndMarksTheJobFailed() throws Exception {
        String application = "queue.full." + UUID.randomUUID();

        mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("type", "API_DOC", "format", "MARKDOWN",
                                "applicationCode", application))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.message").value("export queue is full"));

        Map<String, Object> stored = jdbc.queryForMap(
                "select status, error from export_job where application_code = ?", application);
        assertThat(stored).containsEntry("status", "FAILED")
                .containsEntry("error", "export queue is full");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RejectingExecutorConfiguration {

        @Bean
        @Primary
        TaskExecutor rejectingExportTaskExecutor() {
            return task -> {
                throw new RejectedExecutionException("export queue is full");
            };
        }
    }
}
