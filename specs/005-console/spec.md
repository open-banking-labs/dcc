# 控制台 · 行为规格

- 能力 ID：`005-console`
- 状态：draft
- 关联契约：[mcp-tools](../../contracts/mcp-tools.md)

## 背景

控制台是**人**的入口，不是业务逻辑的第二个实现。它只调用 `/api/v1`，不判断权限、不计算版本兼容。
信息架构按五层组织，而不是按 v1 的四类 artifact。

## 范围

**做**：搜索、概念、字典、实体、物化、生成、影响分析七个页面；统一错误提示；空态与加载态。

**不做**：运营台、质量规则、漂移执行（后续切片）。

## 场景

### S-01 复用检查

```gherkin
GIVEN 后端有字典项 phone.mobile
WHEN 在搜索框输入“手机号”
THEN 列表显示 phone.mobile
AND 显示被引用次数
```

### S-02 创建概念

```gherkin
GIVEN 概念 customer 不存在
WHEN 在概念页提交创建
THEN 列表出现 customer，状态 DRAFT
AND 失败时显示后端错误码与消息
```

### S-03 实体详情

```gherkin
GIVEN 实体 customer 有 1.0.0 与 1.1.0
WHEN 打开详情并切换版本
THEN 字段表随版本变化
AND 字段显示所引用字典项的类型与约束
```

### S-04 生成预览

```gherkin
GIVEN 实体 customer 1.1.0 映射到 crm.customer
WHEN 在生成页选择 DDL
THEN 预览区显示 SQL
AND 显示 model@sha256
AND 可以复制
```

### S-05 错误可读

```gherkin
WHEN 后端返回 CODE_DUPLICATE
THEN 页面提示“编码已存在”，并显示 code
```

### S-06 空态

```gherkin
GIVEN 列表为空
THEN 显示引导操作，而不是空白
```

## 完成定义

- `npm run build` 通过。
- 页面不出现业务规则常量（版本判定、权限判断）。
- 所有请求走统一 `api` 客户端，错误统一处理。
- 开发代理指向 `http://localhost:8080`。
