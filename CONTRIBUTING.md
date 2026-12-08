# Contributing

> 状态：v2
> 更新：2026-12-08

## 先读

1. [AGENTS.md](AGENTS.md) —— 禁令与导航
2. [docs/constitution.md](docs/constitution.md) —— 不可协商原则
3. [docs/architecture.md](docs/architecture.md) —— 模块边界

## 流程

1. 开分支：`feat/` `fix/` `docs/` `chore/`。
2. 先写规格：`specs/NNN-<capability>/spec.md`（场景 + 完成定义），评审通过再拆 `tasks.md`。
3. 一个任务一个场景集，声明允许改动的路径。
4. 实现后跑 `make gate`，绿了再提 PR。
5. PR 正文贴：改了哪个场景、跑了哪条命令、有没有契约变更。

## 提交信息

```
<type>(<scope>): <行为变化>

type: feat | fix | refactor | docs | test | chore
```

## 不要做

- 不要手改生成物（L4 载体）。
- 不要为实现改契约；缺契约写 `changes/` 提案。
- 不要提交真实凭据、构建产物、IDE 配置文件。
- 不要声称“测试通过”，贴 `make gate` 的输出。
