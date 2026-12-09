package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.Locale;

/** Single place that turns protocol input into enum values; every failure is a validation error. */
public final class Enums {

    private Enums() {
    }

    /**
     * Parses a protocol enum value case-insensitively.
     *
     * @throws ValidationFailedException when the value is missing or does not name an enum constant
     */
    public static <T extends Enum<T>> T parse(Class<T> type, String value, String path) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(path + " is required", path);
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new ValidationFailedException(path + " is invalid: " + value, path);
        }
    }
}
