package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.domain.ddl.DdlScript;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.infra.persistence.JdbcDdlScriptStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/v1/ddl-scripts reads the shared use case and filters by application and target. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class DdlScriptRestTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcDdlScriptStore store;

    @Autowired
    private TenantProvider tenants;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void listsStoredScriptsWithVersionChecksumAndTime() throws Exception {
        String target = "crm.rest_" + UUID.randomUUID().toString().substring(0, 8);
        DdlScript script = DdlScript.create(UUID.randomUUID(), tenants.current(), "crm", target, "customer",
                null, "1.1.0", "V001", "ALTER: HASH 分区数 4 -> 8 需人工复核", "POSTGRESQL",
                "-- requires-review: HASH 分区数变化 4 -> 8\n", Instant.parse("2026-12-09T10:00:00Z"), true);
        store.save(script);

        mvc.perform(get("/api/v1/ddl-scripts").param("applicationCode", "crm").param("targetRef", target))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].scriptVersion").value("V001"))
                .andExpect(jsonPath("$[0].description").value("ALTER: HASH 分区数 4 -> 8 需人工复核"))
                .andExpect(jsonPath("$[0].toVersion").value("1.1.0"))
                .andExpect(jsonPath("$[0].script").value("-- requires-review: HASH 分区数变化 4 -> 8\n"))
                .andExpect(jsonPath("$[0].requiresReview").value(true))
                .andExpect(jsonPath("$[0].checksum").value(script.checksum()))
                .andExpect(jsonPath("$[0].createdAt").exists());

        mvc.perform(get("/api/v1/ddl-scripts").param("targetRef", "crm.absent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
