package cn.org.openbanking.dcc;

import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** JSON 401/403 bodies shared by the JWT security filter chain. */
@Configuration(proxyBeanMethods = false)
public class SecurityErrorHandlers {

    @Bean
    AuthenticationEntryPoint dccAuthenticationEntryPoint() {
        return (request, response, exception) -> write(response, HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED", "Authentication required");
    }

    @Bean
    AccessDeniedHandler dccAccessDeniedHandler() {
        return (request, response, exception) -> write(response, HttpStatus.FORBIDDEN,
                "FORBIDDEN", "Access denied");
    }

    private static void write(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        String traceId = MDC.get("traceId");
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString();
        }
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"code\":\"" + escape(code)
                + "\",\"message\":\"" + escape(message)
                + "\",\"traceId\":\"" + escape(traceId) + "\"}");
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
