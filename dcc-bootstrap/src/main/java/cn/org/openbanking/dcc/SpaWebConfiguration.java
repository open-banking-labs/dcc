package cn.org.openbanking.dcc;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * BrowserRouter fallback: extensionless client routes are forwarded to the
 * bundled console. Reserved prefixes and asset paths keep their own handlers.
 * Registration is skipped until the console has actually been built.
 */
@Configuration(proxyBeanMethods = false)
public class SpaWebConfiguration implements WebMvcConfigurer {

    private static final String FORWARD = "forward:/index.html";
    private static final String ROUTE = "(?!api$|mcp$|actuator$|assets$|error$)[^.]+";

    static final List<String> ROUTE_PATTERNS = List.of(
            "/",
            "/{first:" + ROUTE + "}",
            "/{first:" + ROUTE + "}/{segment:[^.]+}",
            "/{first:" + ROUTE + "}/{segment:[^.]+}/{next:[^.]+}",
            "/{first:" + ROUTE + "}/{segment:[^.]+}/{next:[^.]+}/{last:[^.]+}",
            "/{first:" + ROUTE + "}/{segment:[^.]+}/{next:[^.]+}/{last:[^.]+}/{tail:[^.]+}"
    );

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        if (!new ClassPathResource("static/index.html").exists()) {
            return;
        }
        ROUTE_PATTERNS.forEach(pattern -> registry.addViewController(pattern).setViewName(FORWARD));
    }
}
