# 001 · 用例层契约缺口

> 状态：提案，待负责人确认
> 影响：`specs/002-app` · `contracts/mcp-tools.md` · `contracts/error-codes.md`

实现 T-01..T-08 时发现以下未写明之处。当前实现按「临时解释」落地，未改动只读契约；若负责人确认其他语义，按提案调整。

## 1. `ReferenceCounter.countTo` 的 kind 语义

`ReferenceKind` 只有 `ENTITY` / `MATERIALIZATION`，注释称「引用来自哪里」，但方法名是 `countTo`。
字典项 `phone.mobile` 的 `usageCount` 实际是实体字段指向它的数量。

- 临时解释：kind 表示引用**源头**，`countTo(ENTITY, code)` 统计 `from_kind=ENTITY and to_code=code`。
- 待确认：是否扩展枚举为 `DICTIONARY` / `CONCEPT`，并把 kind 定义为目标类型。

## 2. ENTITY EXTEND 的 payload 结构

契约示例只给 `{"code":"customer","fields":[]}`，未区分新增/删除。

- 临时解释：支持 `addFields` / `removeFields` 显式操作；也支持 `fields` 全量列表，按 code 差集推导新增与删除。
- 待确认：是否把 `addFields` / `removeFields` 写入正式契约。

## 3. ENTITY CREATE 的初始版本

架构要求版本号由字段级 diff 判定，契约的 apply CREATE 入参没有 version 字段。

- 临时解释：新实体默认 `1.1.0`，允许 payload 显式传 `version` 覆盖；EXTEND 时版本由领域方法计算。
- 待确认：初始值是否应为 `1.0.0`。

## 4. ChangeRequest 持久化端口

领域层有 `ChangeRequestProposal`，但没有写入端口；infra 有 `change_request` 表和 `ChangeRequestEntity`，却没有构造器与仓储。

- 临时实现：新增 `domain.model.ChangeRequestStore`（端口）与 `infra.persistence.JpaChangeRequestStore`（适配器）；message 以 diff JSON 的 `message` 键落库。
- 待确认：message 是否应写入 `requested_by` 或独立的审计字段。
