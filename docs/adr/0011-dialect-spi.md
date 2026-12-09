# ADR-0011：数据方言用 SPI 注册，不用枚举 + switch

- 状态：已接受
- 日期：2026-12-09
- 决策者：项目负责人

## 背景

当前 DDL 生成把方言写死在三处：

- `TypeMapping` 是静态类，只输出 PostgreSQL 类型；
- `ExportDialect` 是枚举，只有 `POSTGRESQL`；
- `ExportUseCase` 在渲染时硬编码 `ExportDialect.POSTGRESQL`。

要加 MySQL、Oracle、OceanBase、TiDB 或国产数据库，必须同时改枚举、改 switch、改导出用例、改迁移与 DTO。
这违反“对扩展开放、对修改关闭”，也让第三方无法只提供一个实现就接入。

## 决策

方言改为 **SPI + 注册表**：

```java
public interface SqlDialect {
    String code();                 // POSTGRESQL / MYSQL / ORACLE / TIDB / OCEANBASE ...
    String displayName();
    String quote(String identifier);
    String columnType(DataType type, Integer length, Integer precision, Integer scale);
    String tableSuffix(String schema, String table); // 如 ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
}
```

- 每种方言一个 `@Component` 实现；`DialectRegistry` 注入 `List<SqlDialect>` 建 `code -> 实现` 映射。
- 生成器只依赖 `SqlDialect` 接口与注册表，不再出现 `switch (dialect)`。
- 导出任务里方言存 **code 字符串**，合法性由注册表校验；新增方言不需要改 DTO、迁移或枚举。
- 兼容族可复用：TiDB、OceanBase(MySQL 模式) 继承 `MySqlDialect` 只改 `code`/`displayName`。
- 能力目录的 `dialects` 从注册表动态生成。

同样的规则适用于其他可扩展点：

- 导出格式/类型用 `ExportHandler` 注册（type + format → handler），加 PDF/CSV 只加实现；
- 支付、文件存储、目标库结构读取已经是端口（PaymentGateway / ExportFileStore / TargetSchema），保持。

## 理由

1. 新增数据库是产品路线上的确定需求，不能每次都改核心枚举。
2. 注册表让“支持哪些方言”成为运行时事实，能力目录、校验、渲染共用一份来源。
3. 第三方或内部团队可以只交付一个 jar（实现 + `@Component`）就接入。

## 代价与缓解

| 代价 | 缓解 |
|---|---|
| 接口方法需要覆盖不同数据库的差异（标识符、类型、表选项） | 先定义最小集合；差异大的库在自己的实现里处理 |
| 注册表启动时才发现重复 code | 启动时校验重复 code 并 fail fast |
| 测试需要覆盖“新增一个方言”的路径 | 加一个测试用方言，证明不改核心即可注册 |

## 被否决的方案

- **继续用枚举**：每加一种库都要改 4 个模块和数据库迁移。
- **if/else 判断数据库名**：短期快，长期不可维护，且无法让外部只提供实现。
