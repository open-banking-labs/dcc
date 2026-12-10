package cn.org.openbanking.dcc.adapter.mcp;

import io.modelcontextprotocol.server.McpServer.SyncSpecification;
import org.springframework.ai.mcp.customizer.McpSyncServerCustomizer;
import org.springframework.stereotype.Component;

/** Installs the DCC URI-template matcher on the sync MCP server built by Spring AI. */
@Component
final class McpSyncServerTemplateCustomizer implements McpSyncServerCustomizer {

    private final DccUriTemplateManagerFactory factory;

    McpSyncServerTemplateCustomizer(DccUriTemplateManagerFactory factory) {
        this.factory = factory;
    }

    @Override
    public void customize(SyncSpecification<?> specification) {
        specification.uriTemplateManagerFactory(factory);
    }
}
