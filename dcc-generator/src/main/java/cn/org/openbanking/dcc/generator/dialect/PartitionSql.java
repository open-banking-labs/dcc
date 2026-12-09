package cn.org.openbanking.dcc.generator.dialect;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** SQL literal rendering shared by the native-partition dialects. */
final class PartitionSql {

    private static final Pattern NUMERIC = Pattern.compile("-?\\d+(\\.\\d+)?");

    private PartitionSql() {
    }

    static String literal(String value) {
        String text = value.trim();
        String upper = text.toUpperCase(Locale.ROOT);
        if (NUMERIC.matcher(text).matches() || upper.equals("NULL") || upper.equals("MINVALUE")
                || upper.equals("MAXVALUE") || upper.startsWith("INTERVAL ") || upper.startsWith("DATE ")
                || upper.startsWith("TIMESTAMP ")) {
            return text;
        }
        if (text.length() >= 2 && text.startsWith("'") && text.endsWith("'")) {
            return text;
        }
        return "'" + text.replace("'", "''") + "'";
    }

    static String list(List<String> values) {
        return values.stream().map(PartitionSql::literal).reduce((a, b) -> a + ", " + b).orElse("");
    }

    static String name(String base, int index) {
        return base + "_p" + index;
    }
}
