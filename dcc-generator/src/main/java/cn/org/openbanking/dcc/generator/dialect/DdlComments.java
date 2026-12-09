package cn.org.openbanking.dcc.generator.dialect;

/** Shared comment escaping for generated migration statements. */
final class DdlComments {

    private DdlComments() {
    }

    static String literal(String comment) {
        if (comment == null || comment.isBlank()) {
            return "";
        }
        return comment.replace("'", "''").replace("\r", " ").replace("\n", " ");
    }
}
