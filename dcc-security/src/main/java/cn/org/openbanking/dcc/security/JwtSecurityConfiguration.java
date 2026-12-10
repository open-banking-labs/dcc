package cn.org.openbanking.dcc.security;

import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** JWT mode: HS256 bearer tokens carry tenant and role claims. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SecurityProperties.class)
@EnableWebSecurity
@ConditionalOnProperty(name = "dcc.security.mode", havingValue = "jwt")
public class JwtSecurityConfiguration {

    private static final String ROLES_CLAIM = "roles";

    /** Explicit SPA routes only: an unknown extensionless path must not become public. */
    private static final List<String> PUBLIC_ROUTES = List.of(
            "/", "/search",
            "/concepts", "/concepts/**",
            "/dictionaries", "/dictionaries/**",
            "/entities", "/entities/**",
            "/materializations", "/generate", "/exports", "/exports/**", "/impact",
            "/ddl-scripts", "/ddl-scripts/**",
            "/quality-rules", "/change-requests", "/admin",
            "/assets/**", "/index.html", "/favicon.ico");

    @Bean
    public JwtDecoder jwtDecoder(SecurityProperties properties) {
        String secret = properties.getJwt().getSecret();
        byte[] keyBytes = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("dcc.security.jwt.secret must be at least 32 bytes for HS256");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(
                new SecretKeySpec(keyBytes, MacAlgorithm.HS256.getName())).build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator();
        timestamps.setAllowEmptyExpiryClaim(false);
        List<OAuth2TokenValidator<Jwt>> validators = new ArrayList<>();
        validators.add(timestamps);
        String issuer = properties.getJwt().getIssuer();
        if (issuer != null && !issuer.isBlank()) {
            validators.add(new JwtIssuerValidator(issuer));
        }
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(validators));
        return decoder;
    }

    /** "roles" values become authorities verbatim: no SCOPE_ or ROLE_ prefix. */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(ROLES_CLAIM);
        authorities.setAuthorityPrefix("");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    SecurityFilterChain jwtSecurityFilterChain(HttpSecurity http, JwtAuthenticationConverter converter,
                                               AuthenticationEntryPoint authenticationEntryPoint,
                                               AccessDeniedHandler accessDeniedHandler) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health", "/error").permitAll()
                        .requestMatchers(PUBLIC_ROUTES.toArray(String[]::new)).permitAll()
                        // Prefixes mirror ApiPaths (dcc-adapter-web); update both per ADR-0014.
                        .requestMatchers("/api/admin", "/api/admin/**").hasAuthority("DCC_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/change-requests/*/approve",
                                "/api/v1/change-requests/*/reject").hasAuthority("DCC_ADMIN")
                        .requestMatchers("/mcp", "/mcp/**").hasAnyAuthority("DCC_WRITER", "DCC_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1", "/api/v1/**")
                        .hasAnyAuthority("DCC_READER", "DCC_WRITER", "DCC_ADMIN")
                        .requestMatchers("/api/v1", "/api/v1/**")
                        .hasAnyAuthority("DCC_WRITER", "DCC_ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    @Bean
    TenantProvider jwtTenantProvider(SecurityProperties properties) {
        String claimName = properties.getJwt().getTenantClaim();
        return () -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (!(authentication instanceof JwtAuthenticationToken jwtToken)) {
                throw new ForbiddenTenantException("JWT authentication is required");
            }
            Object claim = jwtToken.getToken().getClaim(claimName);
            if (!(claim instanceof String value) || value.isBlank()) {
                throw new ForbiddenTenantException("Missing tenant claim: " + claimName);
            }
            try {
                return new TenantId(UUID.fromString(value));
            } catch (IllegalArgumentException e) {
                throw new ForbiddenTenantException("Invalid tenant claim: " + claimName);
            }
        };
    }
}
