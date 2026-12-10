package cn.org.openbanking.dcc.adapter.mcp;

import io.modelcontextprotocol.util.DefaultMcpUriTemplateManagerFactory;
import io.modelcontextprotocol.util.McpUriTemplateManager;
import io.modelcontextprotocol.util.McpUriTemplateManagerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Disambiguates URI templates that share the same concrete URI shape.
 *
 * <p>{@code meta://dictionary/{code}} and {@code meta://dictionary/{group}} both match any
 * {@code meta://dictionary/<segment>} URI. When the SDK resolves a {@code ref/resource} completion
 * reference it matches the reference's template literal against every registered template and
 * keeps the first hit, so a group reference could be validated against the code template and
 * rejected as "argument not found". The wrapper only changes template-against-template matching:
 * a reference template is matched by a registered template with exactly the same variable names.
 * Concrete URIs (reads, subscriptions) keep the SDK's default matching.
 */
@Component
final class DccUriTemplateManagerFactory implements McpUriTemplateManagerFactory {

    private static final Pattern VARIABLE = Pattern.compile("\\{([^}]+)}");

    private final McpUriTemplateManagerFactory delegate = new DefaultMcpUriTemplateManagerFactory();

    @Override
    public McpUriTemplateManager create(String template) {
        McpUriTemplateManager base = delegate.create(template);
        List<String> names = variables(template);
        return new McpUriTemplateManager() {
            @Override
            public List<String> getVariableNames() {
                return base.getVariableNames();
            }

            @Override
            public Map<String, String> extractVariableValues(String uri) {
                return base.extractVariableValues(uri);
            }

            @Override
            public boolean isUriTemplate(String uri) {
                return base.isUriTemplate(uri);
            }

            @Override
            public boolean matches(String uri) {
                if (base.isUriTemplate(uri) && !variables(uri).equals(names)) {
                    return false;
                }
                return base.matches(uri);
            }
        };
    }

    private static List<String> variables(String uri) {
        List<String> values = new ArrayList<>();
        Matcher matcher = VARIABLE.matcher(uri);
        while (matcher.find()) {
            values.add(matcher.group(1));
        }
        return values;
    }
}
