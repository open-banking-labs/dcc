# 持久化 · 行为规格

- 能力 ID：`001-persistence`
- 状态：draft
- 关联契约：[domain-model](../../contracts/domain-model.md) · [ADR-0008](../../docs/adr/0008-snapshot-persistence.md)

## 背景

领域内核已经能表达五层规则，但还没有落地。这一片把 L1–L3 存进 PostgreSQL，
并建立供搜索、影响分析使用的投影表。

## 范围

**做**：

- Flyway baseline：租户、概念、字典、实体、实体版本、映射、引用、变更请求
- JPA 实体与仓储实现
- 快照读写与哈希校验
- 引用投影
- 租户隔离

**不做**：REST、MCP、生成器、控制台、平台面。

## 场景

### S-01 概念往返

```gherkin
GIVEN 空库
WHEN 保存 Concept(customer)
AND 按 code 读回
THEN 字段与别名一致
AND 状态为 DRAFT
```

### S-02 版本不可变

```gherkin
GIVEN 实体 customer 已保存 1.1.0
WHEN 用完全相同的内容再保存一次
THEN 不产生新版本
AND 版本号仍为 1.1.0
```

### S-03 读回指定版本

```gherkin
GIVEN 实体有 1.1.0 与 1.2.0
WHEN 读取 1.1.0
THEN 返回 1.1.0 的快照
AND contentHash 与保存时一致
```

### S-04 引用投影

```gherkin
GIVEN 实体 customer 的 mobile 字段引用字典项 phone.mobile
WHEN 保存实体
THEN reference 表中存在一条 ENTITY→DICTIONARY 的记录
AND 按字典项查询能列出该引用
```

### S-05 迁移可重复

```gherkin
GIVEN 空库
WHEN 执行 Flyway migrate 两次
THEN 第二次无变更
AND 所有表存在
```

### S-06 租户隔离

```gherkin
GIVEN 租户 A 有概念 customer
WHEN 以租户 B 查询
THEN 查不到
```

## 完成定义

- `./mvnw -pl dcc-infra test` 通过（集成测试需要 Docker）。
- 若本机无 Docker，使用 H2 兼容模式并显式标注限制。
- 迁移脚本符合 `V<version>__<name>.sql` 命名。
