# 术语

> 状态：v2
> 更新：2026-12-08
> 只收本项目会反复用到的词。新增词先确认它真的会被反复用。

| 术语 | 英文 | 定义 |
|---|---|---|
| 事实源 | Source of Truth | 元数据平台里的定义。代码、markdown、数据库注释都不是 |
| 概念 | Concept | 业务词汇，如“客户”“账户”。只有语义，没有类型 |
| 字典项 | DictionaryItem | 可复用的字段定义：类型、长度、精度、枚举、约束。v1 的 DataStandard 归此 |
| 逻辑实体 | LogicalEntity | 概念的结构化，字段引用字典项，带版本。`@MetaRef` 指向它 |
| 逻辑字段 | LogicalField | 实体里的一个字段，绑定字典项或基础类型 |
| 物化映射 | Materialization | 一个实体版本如何落到某个目标：表、接口、消息 |
| 载体 | Artifact | 物化的结果：物理表、接口定义、消息结构。只读 |
| 治理 | Governance | 审批、策略、血缘、审计的横切层 |
| 锚点 | `@MetaRef` | 代码里指向实体 / 字段的引用标记，不携带描述 |
| 漂移 | Drift | 真实库、真实代码与元数据定义不一致 |
| 引用展开 | Reference Expansion | Resource 返回时内联被引用字典项的类型和约束，避免二次查询 |
| 兼容扩展 | Compatible Extension | 加可选字段、加映射、加衍生；自动放行，minor |
| 破坏性变更 | Breaking Change | 删字段、改类型、改主键、改语义；必须审批，major |
| 建设闭环 | Build Loop | search → validate → apply → map → generate → impact → drift |
| 复用检查 | Reuse Check | 建新东西前先搜有没有现成的，返回候选与被引用次数 |
| 影响分析 | Impact Analysis | 改一个定义之前，先算谁会被破坏 |
| 物化 | Materialize | 把映射渲染成载体，不改变语义 |
