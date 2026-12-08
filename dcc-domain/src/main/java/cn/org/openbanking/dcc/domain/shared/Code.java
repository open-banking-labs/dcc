package cn.org.openbanking.dcc.domain.shared;

import java.util.regex.Pattern;

/** Tenant-scoped human readable identity: lowercase, dot separated, 2-64 characters. */
public record Code(String value) {

    private static final Pattern PATTERN = Pattern.compile("[a-z][a-z0-9_.]{1,63}");

    public Code {
        if (value == null || !PATTERN.matcher(value).matches()) {
            throw new ValidationFailedException(
                    "Invalid code: " + value,
                    "code must match [a-z][a-z0-9_.]{1,63}");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
