# dcc-metaref

构建期的 `@MetaRef` 锚点校验器：**无 Spring 依赖，不依赖任何 DCC 模块，不提供 Spring 自动配置**。
校验器只读，不会写元数据；业务项目自行提供 `MetaRefLookup` 并在构建阶段调用它。

## 1. 加依赖

```xml
<dependency>
    <groupId>cn.org.openbanking</groupId>
    <artifactId>dcc-metaref</artifactId>
    <version>2.0.0-SNAPSHOT</version>
</dependency>
```

## 2. 标锚点

```java
import cn.org.openbanking.dcc.metaref.MetaRef;

@MetaRef(entityCode = "customer", version = "1.2.0")
public class CustomerRow {
    @MetaRef(entityCode = "customer", version = "1.2.0", fieldCode = "mobile")
    private String mobile;
}
```

类上只标实体与版本；字段上 `entityCode`、`version`、`fieldCode` 都不能为空。
代码里只放锚点，不复制字段描述、枚举值或长度约束。

## 3. 实现查找

```java
MetaRefLookup lookup = new MetaRefLookup() {
    @Override
    public boolean entityVersionExists(String entityCode, String version) {
        return platform.contains(entityCode + "@" + version);
    }

    @Override
    public boolean fieldExists(String entityCode, String version, String fieldCode) {
        return platform.contains(entityCode + "@" + version + "." + fieldCode);
    }

    @Override
    public boolean entityExists(String entityCode) {
        return platform.knowsEntity(entityCode);
    }
};
```

`entityExists` 是默认方法：不覆盖时用 `entityVersionExists(entityCode, "")` 探测，需让查找方把空版本理解为“任意版本”。
覆盖它可以精确区分 UNKNOWN_ENTITY 与 UNKNOWN_VERSION。

## 4. 构建期扫描

```java
List<Violation> violations = new MetaRefValidator(lookup).scan(List.of(CustomerRow.class));
if (!violations.isEmpty()) {
    throw new IllegalStateException("Invalid @MetaRef anchors: " + violations);
}
```

把这段放进业务项目的 JUnit 测试或构建插件并在 CI 中执行即可；没有自动配置，也没有运行时扫描。
`scan` 接受任意 `Collection<Class<?>>`，返回 `Violation(code, target, message)`：

| code | 含义 |
| --- | --- |
| `UNKNOWN_ENTITY` | `entityCode` 为空，或实体在平台不存在 |
| `UNKNOWN_VERSION` | `version` 为空，或实体存在但该版本不存在 |
| `UNKNOWN_FIELD` | 字段锚点的 `fieldCode` 为空，或该版本下字段不存在 |
