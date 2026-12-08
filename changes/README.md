# changes/ · 契约变更提案

> 状态：v2，骨架
> 更新：2026-12-08

AI 发现契约缺失或矛盾时，不能自己改 `contracts/`，只能在这里写提案。

## 流程

1. 新建 `changes/NNN-短横线标题.md`，编号递增。
2. 写清：现状、为什么契约不够、建议改成什么、影响哪些实现与规格。
3. 人评审。批准后由负责人修改 `contracts/`。
4. 实现跟进；实现跟上之前 `make gate` 应当是红的——这是预期的。

## 模板

```markdown
# 001 为实体版本补充兼容性判定

## 现状
contracts/domain-model.md 只定义了字段级 diff，没有定义“什么算兼容”。

## 建议
新增兼容性判定表：加可选字段 = minor；删字段 = major。

## 影响
- contracts/domain-model.md
- specs/001-entity-versioning/spec.md
- dcc-domain VersionPolicy

## 风险
判定过严会让 Agent 频繁触发审批，需要观察真实变更分布。
```

## 不要做

- 不要为了实现方便改契约。
- 不要在提案里夹带实现代码。
- 不要跳过评审直接改 `contracts/`。
