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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Export endpoints through the real Spring context: catalog, 202, polling and attachment download. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class ExportRestTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JsonMapper objectMapper;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void catalogReturnsTypesFormatsTemplatesApplicationsAndCounts() throws Exception {
        mvc.perform(get("/api/v1/exports/catalog"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.types.length()").value(3))
                .andExpect(jsonPath("$.formats.length()").value(5))
                .andExpect(jsonPath("$.templates.length()").value(3))
                .andExpect(jsonPath("$.types[2].dialects.length()").value(5))
                .andExpect(jsonPath("$.types[2].dialects[0]").value("MYSQL"))
                .andExpect(jsonPath("$.types[2].description").value(
                        "导出为迁移历史（按 scriptVersion 顺序执行）；baseline=true 附带 V000 全量"))
                .andExpect(jsonPath("$.types[2].baselineSupported").value(true))
                .andExpect(jsonPath("$.types[0].baselineSupported").value(false))
                .andExpect(jsonPath("$.types[0].dialects.length()").value(0))
                .andExpect(jsonPath("$.counts.apis").isNumber())
                .andExpect(jsonPath("$.counts.dictionaries").isNumber())
                .andExpect(jsonPath("$.counts.entities").isNumber());
    }

    @Test
    void ddlJobStoresTheRequestedDialectCode() throws Exception {
        String application = "export.mysql." + UUID.randomUUID();
        mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "DDL", "format", "SQL", "dialect", "MYSQL",
                                "applicationCode", application))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.dialectCode").value("MYSQL"));

        mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "DDL", "format", "SQL", "dialect", "NOPE"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.supported[0]").value("MYSQL"));
    }

    @Test
    void baselineIsAcceptedForDdlOnly() throws Exception {
        mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "DDL", "format", "SQL", "baseline", true))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.baseline").value(true));

        mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "API_DOC", "format", "MARKDOWN", "baseline", true))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.violations[0]").value("baseline"));
    }

    @Test
    void invalidFormatIsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "API_DOC", "format", "XLSX"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void createReturnsAcceptedAndFileCanBeDownloaded() throws Exception {
        MvcResult created = mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "API_DOC", "format", "HTML"))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(header().exists("Location"))
                .andReturn();
        String exportId = objectMapper.readTree(created.getResponse().getContentAsString()).get("exportId").asText();

        String status = "PENDING";
        for (int attempt = 0; attempt < 100 && !status.equals("SUCCEEDED") && !status.equals("FAILED"); attempt++) {
            Thread.sleep(20);
            MvcResult poll = mvc.perform(get("/api/v1/exports/" + exportId)).andExpect(status().isOk()).andReturn();
            status = objectMapper.readTree(poll.getResponse().getContentAsString()).get("status").asText();
        }
        assertThat(status).isEqualTo("SUCCEEDED");

        MvcResult file = mvc.perform(get("/api/v1/exports/" + exportId + "/file"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/html"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.startsWith("attachment;")))
                .andReturn();
        assertThat(new String(file.getResponse().getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8))
                .contains("<h1>API 文档</h1>");

        mvc.perform(get("/api/v1/exports/" + UUID.randomUUID() + "/file"))
                .andExpect(status().isNotFound());
    }

    @Test
    void listReturnsOnlyCreatedJobs() throws Exception {
        mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "DICTIONARY", "format", "XLSX",
                                "codes", List.of("phone.mobile")))))
                .andExpect(status().isAccepted());
        mvc.perform(get("/api/v1/exports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
