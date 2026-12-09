package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.client.ErrorResponse;
import cn.org.openbanking.dcc.domain.platform.PlatformStore;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * Rejects every tenant-scoped request whose tenant is not ACTIVE. Registered just after the
 * Spring Security filter chain ({@link #ORDER} &gt; -100) so a JWT tenant claim has already been
 * authenticated, and before the DispatcherServlet so no controller is reached.
 */
@Component
public final class TenantStatusFilter extends OncePerRequestFilter implements Ordered {

    /** Spring Security's default filter order is -100; running at -90 places this filter after it. */
    public static final int ORDER = -90;

    static final String ACTIVE = "ACTIVE";

    private final TenantProvider tenants;
    private final PlatformStore store;
    private final JsonMapper mapper;

    public TenantStatusFilter(TenantProvider tenants, PlatformStore store, JsonMapper mapper) {
        this.tenants = tenants;
        this.store = store;
        this.mapper = mapper;
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (isPublicResource(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        TenantId tenant;
        try {
            tenant = tenants.current();
        } catch (RuntimeException error) {
            write(response, ErrorCode.FORBIDDEN, "Tenant cannot be resolved");
            return;
        }

        String status = store.tenantStatus(tenant.value()).orElse(null);
        if (!ACTIVE.equals(status)) {
            write(response, ErrorCode.TENANT_INACTIVE, "Tenant is not active: " + tenant.value());
            return;
        }
        filterChain.doFilter(request, response);
    }

    /** Health checks and the bundled console assets must stay reachable for every tenant. */
    private static boolean isPublicResource(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals("/actuator/health") || path.startsWith("/actuator/health/")
                || path.equals("/") || path.equals("/index.html") || path.equals("/favicon.ico")
                || path.startsWith("/assets/");
    }

    private void write(HttpServletResponse response, ErrorCode code, String message) throws IOException {
        ErrorResponse body = new ErrorResponse(code.name(), message, Map.of(), traceId());
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(mapper.writeValueAsString(body));
    }

    private static String traceId() {
        String traceId = MDC.get("traceId");
        return traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId;
    }
}
