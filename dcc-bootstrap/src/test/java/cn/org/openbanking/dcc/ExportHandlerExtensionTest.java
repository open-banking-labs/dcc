package cn.org.openbanking.dcc;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A handler declared only in test configuration shows up in the catalog and can render a job. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@Import(PdfLikeExportHandlerConfiguration.class)
class ExportHandlerExtensionTest {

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
    void testOnlyHandlerAppearsInCatalog() throws Exception {
        mvc.perform(get("/api/v1/exports/catalog"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.types.length()").value(3))
                .andExpect(jsonPath("$.formats.length()").value(5))
                .andExpect(jsonPath("$.types[1].type").value("DICTIONARY"))
                .andExpect(jsonPath("$.types[1].formats[*]").value(hasItem("MARKDOWN")));
    }

    @Test
    void testOnlyHandlerCanExportPdfLikeBytes() throws Exception {
        MvcResult created = mvc.perform(post("/api/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "type", "DICTIONARY", "format", "MARKDOWN"))))
                .andExpect(status().isAccepted())
                .andReturn();
        String id = objectMapper.readTree(created.getResponse().getContentAsString()).get("exportId").asText();

        String status = "PENDING";
        for (int attempt = 0; attempt < 100 && !status.equals("SUCCEEDED") && !status.equals("FAILED"); attempt++) {
            MvcResult poll = mvc.perform(get("/api/v1/exports/" + id)).andExpect(status().isOk()).andReturn();
            status = objectMapper.readTree(poll.getResponse().getContentAsString()).get("status").asText();
        }
        assertThat(status).isEqualTo("SUCCEEDED");

        MvcResult file = mvc.perform(get("/api/v1/exports/" + id + "/file"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(new String(file.getResponse().getContentAsByteArray()))
                .startsWith("%PDF-1.4");
    }
}
