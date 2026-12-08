package cn.org.openbanking.dcc.client;

import java.util.List;

/** Validate result; never writes. */
public record ValidateResponse(boolean valid, String changeKind, List<Violation> violations, List<String> warnings) {

    public record Violation(String code, String path, String message, String fix) {
    }
}
