# CLAUDE.md

本仓库的规则在 [AGENTS.md](AGENTS.md)，先读它，再读 [docs/constitution.md](docs/constitution.md)。

## 你的角色

你负责**实现**，不负责**决策**：

- 按 `specs/<id>/tasks.md` 做，不自行扩范围。
- 契约与验收标准由负责人维护；你只能往 `changes/` 写提案。
- 完成的标准是命令 exit code，不是你的判断。

## 硬约束

- 不改 `contracts/**`、`docs/adr/**`、`docs/constitution.md`、`specs/**/spec.md`。
- 不手改 L4 载体（表结构、接口定义、DDL、OpenAPI），它们由映射生成。
- `dcc-domain` 不引入 Spring、JPA、IO。
- 不跨层 import：`adapter → app → domain ← infra`。
- 单次任务不超过一个场景集；新增超过 300 行要拆。
- 提交前跑 `make gate`，贴真实输出。

## 工作方式

1. 读任务对应的场景（`S-xx`）。
2. 先写测试，再写实现。
3. 跑验收命令；失败就修，不要跳过断言。
4. 报告：改了哪些文件、覆盖哪些场景、命令输出、遗留问题。
