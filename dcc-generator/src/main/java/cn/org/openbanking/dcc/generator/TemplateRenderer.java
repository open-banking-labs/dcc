package cn.org.openbanking.dcc.generator;

import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Standalone Thymeleaf renderer for text templates under {@code templates/}. TEXT mode emits every
 * value verbatim: templates use {@code [(${...})]} and nothing is HTML-escaped.
 */
@Component
public final class TemplateRenderer {

    private final SpringTemplateEngine engine;

    public TemplateRenderer() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".tpl");
        // ".json" and ".java" are recognised extensions: force ".tpl" even for those names.
        resolver.setForceSuffix(true);
        resolver.setTemplateMode(TemplateMode.TEXT);
        resolver.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resolver.setCacheable(true);
        // SpringStandardDialect evaluates SpEL, so no OGNL dependency is needed.
        engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
    }

    public String process(String template, Map<String, Object> variables) {
        return engine.process(template, new Context(Locale.ROOT, variables));
    }

    /** Convenience for an even number of alternating variable names and values. */
    public String process(String template, Object... variables) {
        Map<String, Object> model = new LinkedHashMap<>();
        for (int i = 0; i < variables.length; i += 2) {
            model.put((String) variables[i], variables[i + 1]);
        }
        return process(template, model);
    }
}
