package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.client.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/** JSON 401/403 bodies shared by the JWT security filter chain. */
@Configuration(proxyBeanMethods = false)
public class SecurityErrorHandlers {

    private static final Logger log = LoggerFactory.getLogger(SecurityErrorHandlers.class);

    private final JsonMapper mapper;

    public SecurityErrorHandlers(JsonMapper mapper) {
        this.mapper = mapper;
    }

    @Bean
    AuthenticationEntryPoint dccAuthenticationEntryPoint() {
        return (request, response, exception) -> write(request, response, HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED", "Authentication required");
    }

    @Bean
    AccessDeniedHandler dccAccessDeniedHandler() {
        return (request, response, exception) -> write(request, response, HttpStatus.FORBIDDEN,
                "FORBIDDEN", "Access denied");
    }

    private void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String code,
                       String message) throws IOException {
        log.debug("Security error {} for {} {}", status.value(), request.getMethod(), request.getRequestURI());
        ErrorResponse body = new ErrorResponse(code, message, Map.of(), traceId());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(mapper.writeValueAsString(body));
    }

    private static String traceId() {
        String traceId = MDC.get("traceId");
        return traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId;
    }
}
