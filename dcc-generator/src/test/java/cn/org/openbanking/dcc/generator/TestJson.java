package cn.org.openbanking.dcc.generator;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Dependency-free JSON parser used only by tests to prove the generated document is valid JSON. */
final class TestJson {

    private final String text;
    private int at;

    private TestJson(String text) {
        this.text = text;
    }

    static Object parse(String text) {
        TestJson parser = new TestJson(text);
        Object value = parser.value();
        parser.space();
        if (parser.at != text.length()) {
            throw new IllegalArgumentException("Trailing JSON content at " + parser.at);
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value) {
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    static List<Object> array(Object value) {
        return (List<Object>) value;
    }

    static String string(Object value) {
        return (String) value;
    }

    static Object get(Object root, String... path) {
        Object current = root;
        for (String key : path) {
            current = object(current).get(key);
        }
        return current;
    }

    private Object value() {
        space();
        char c = text.charAt(at);
        return switch (c) {
            case '{' -> objectValue();
            case '[' -> arrayValue();
            case '"' -> stringValue();
            case 't' -> literal("true", Boolean.TRUE);
            case 'f' -> literal("false", Boolean.FALSE);
            case 'n' -> literal("null", null);
            default -> numberValue();
        };
    }

    private Map<String, Object> objectValue() {
        expect('{');
        Map<String, Object> result = new LinkedHashMap<>();
        space();
        if (peek() == '}') {
            at++;
            return result;
        }
        while (true) {
            space();
            String key = stringValue();
            space();
            expect(':');
            result.put(key, value());
            space();
            char c = text.charAt(at++);
            if (c == '}') {
                return result;
            }
            if (c != ',') {
                throw new IllegalArgumentException("Expected ',' or '}' at " + (at - 1));
            }
        }
    }

    private List<Object> arrayValue() {
        expect('[');
        List<Object> result = new ArrayList<>();
        space();
        if (peek() == ']') {
            at++;
            return result;
        }
        while (true) {
            result.add(value());
            space();
            char c = text.charAt(at++);
            if (c == ']') {
                return result;
            }
            if (c != ',') {
                throw new IllegalArgumentException("Expected ',' or ']' at " + (at - 1));
            }
        }
    }

    private String stringValue() {
        expect('"');
        StringBuilder out = new StringBuilder();
        while (true) {
            char c = text.charAt(at++);
            if (c == '"') {
                return out.toString();
            }
            if (c != '\\') {
                if (c < 0x20) {
                    throw new IllegalArgumentException("Unescaped control character at " + (at - 1));
                }
                out.append(c);
                continue;
            }
            char escaped = text.charAt(at++);
            switch (escaped) {
                case '"', '\\', '/' -> out.append(escaped);
                case 'b' -> out.append('\b');
                case 'f' -> out.append('\f');
                case 'n' -> out.append('\n');
                case 'r' -> out.append('\r');
                case 't' -> out.append('\t');
                case 'u' -> {
                    out.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
                    at += 4;
                }
                default -> throw new IllegalArgumentException("Bad escape at " + (at - 1));
            }
        }
    }

    private Object literal(String token, Object value) {
        if (!text.startsWith(token, at)) {
            throw new IllegalArgumentException("Bad literal at " + at);
        }
        at += token.length();
        return value;
    }

    private BigDecimal numberValue() {
        int start = at;
        while (at < text.length() && "-+.eE0123456789".indexOf(text.charAt(at)) >= 0) {
            at++;
        }
        if (start == at) {
            throw new IllegalArgumentException("Expected value at " + at);
        }
        return new BigDecimal(text.substring(start, at));
    }

    private void space() {
        while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
            at++;
        }
    }

    private char peek() {
        return text.charAt(at);
    }

    private void expect(char expected) {
        if (text.charAt(at) != expected) {
            throw new IllegalArgumentException("Expected '" + expected + "' at " + at);
        }
        at++;
    }
}
