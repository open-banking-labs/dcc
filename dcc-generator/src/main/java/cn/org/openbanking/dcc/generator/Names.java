package cn.org.openbanking.dcc.generator;

import java.util.Locale;
import java.util.Set;

/** Deterministic identifier and literal helpers shared by the templates. */
final class Names {

    private static final Set<String> KEYWORDS = Set.of("class", "record", "enum", "public", "private", "protected",
            "static", "final", "new", "void", "int", "long", "double", "float", "boolean", "byte", "char",
            "short", "if", "else", "for", "while", "return", "package", "import", "interface", "this", "super");

    private Names() {
    }

    static String className(String code) {
        String identifier = javaIdentifier(code);
        if (identifier.isEmpty()) {
            return "Generated";
        }
        return identifier.substring(0, 1).toUpperCase(Locale.ROOT) + identifier.substring(1);
    }

    static String javaIdentifier(String value) {
        StringBuilder result = new StringBuilder();
        boolean upperNext = false;
        String text = value == null ? "" : value.trim();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                result.append(upperNext ? Character.toUpperCase(c) : c);
                upperNext = false;
            } else {
                upperNext = result.length() > 0;
            }
        }
        String identifier = result.toString();
        if (identifier.isEmpty()) {
            return "field";
        }
        if (Character.isDigit(identifier.charAt(0))) {
            identifier = "f" + identifier;
        }
        if (KEYWORDS.contains(identifier)) {
            identifier += "Field";
        }
        return identifier;
    }

    static String javaString(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
