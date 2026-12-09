package cn.org.openbanking.dcctest;

import cn.org.openbanking.dcc.security.JwtSecurityConfiguration;
import cn.org.openbanking.dcc.security.SecurityProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/** Minimal context for testing JWT bean creation without starting the web layer. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SecurityProperties.class)
public class JwtDecoderOnlyConfiguration {

    @Bean
    public JwtDecoder jwtDecoder(SecurityProperties properties) {
        return new JwtSecurityConfiguration().jwtDecoder(properties);
    }
}
