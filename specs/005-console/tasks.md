# 控制台 · 任务

| ID | 任务 | 场景 | layer | 允许改动 | 验收命令 |
|---|---|---|---|---|---|
| T-01 | Vite + React + TS + Tailwind 脚手架，代理 `/api` | 全部 | ui | `dcc-console/**` | `npm run build` |
| T-02 | API 客户端与错误模型 | S-05 | ui | `src/api/**` | `npm run build` |
| T-03 | 布局与路由（搜索/概念/字典/实体/物化/生成/影响） | 全部 | ui | `src/**` | `npm run build` |
| T-04 | 搜索页与复用候选 | S-01 | ui | `src/pages/search/**` | `npm run build` |
| T-05 | 概念页（列表/创建/详情） | S-02 | ui | `src/pages/concepts/**` | `npm run build` |
| T-06 | 字典页（列表/详情） | S-03 | ui | `src/pages/dictionaries/**` | `npm run build` |
| T-07 | 实体页（版本切换、字段展开） | S-03 | ui | `src/pages/entities/**` | `npm run build` |
| T-08 | 生成页（预览/复制/下载） | S-04 | ui | `src/pages/generate/**` | `npm run build` |
| T-09 | 空态与加载态 | S-06 | ui | `src/components/**` | `npm run build` |

## 完成定义

- `npm run build` 通过。
- 页面不硬编码业务规则。
- 错误提示统一走 `ApiError` 组件。
