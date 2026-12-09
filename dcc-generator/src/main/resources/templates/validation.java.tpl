// generated from [(${modelHeader})]
// entity@version: [(${entityRef})]
package [(${packageName})];

public final class [(${name})] {
    public void validate([(${dto})] value) {
        if (value == null) {
            throw new IllegalArgumentException("value is required");
        }
[# th:each="f,it : ${fields}"][# th:if="${f.required}"]        if (value.[(${f.javaName})]() == null) {
            throw new IllegalArgumentException("[(${f.targetField})] is required");
        }
[/][# th:if="${f.stringType and f.maxLength != null}"]        if (value.[(${f.javaName})]() != null && value.[(${f.javaName})]().length() > [(${f.maxLength})]) {
            throw new IllegalArgumentException("[(${f.targetField})] exceeds [(${f.maxLength})] characters");
        }
[/][# th:if="${f.stringType and f.javaPattern != null and f.javaPattern != ''}"]        if (value.[(${f.javaName})]() != null && !java.util.regex.Pattern.compile("[(${f.javaPattern})]").matcher(value.[(${f.javaName})]()).matches()) {
            throw new IllegalArgumentException("[(${f.targetField})] does not match pattern");
        }
[/][/]    }
}
