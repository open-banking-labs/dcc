package cn.org.openbanking.dcc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Single application exposing /api and /mcp. Security mode is configured by dcc.security.mode. */
@SpringBootApplication
public class DccApplication {

    public static final String DEFAULT_TENANT_ID = "00000000-0000-0000-0000-000000000001";

    public static void main(String[] args) {
        SpringApplication.run(DccApplication.class, args);
    }
}
