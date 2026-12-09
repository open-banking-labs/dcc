// generated from [(${modelHeader})]
// entity@version: [(${entityRef})]
package [(${packageName})];

public record [(${name})](
[# th:each="f,it : ${fields}"]    [(${f.type})] [(${f.name})][# th:if="${!it.last}"],[/]
[/]) {
}
