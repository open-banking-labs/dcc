# 平台面 · 行为规格

- 能力 ID：`007-platform`
- 状态：draft
- 关联契约：[PLAN](../../docs/PLAN.md) · [ADR-0007](../../docs/adr/0007-platform-plane.md)

## 背景

元数据面已经能建、能生成。平台面回答“谁能用、用多少、付多少”。
这一片先做租户、套餐、配额、计量、账单，不做支付渠道。

## 范围

**做**：租户 CRUD、套餐与配额、按租户解析上下文、用量记录、账单汇总、配额阻断、可替换支付端口（默认 fake 实现）。

**不做**：真实支付渠道对接、发票 PDF、税务、多级经销商。

## 场景

### S-01 创建租户

```gherkin
WHEN POST /api/admin/tenants {code, name, planCode}
THEN 201
AND 可以用 X-Tenant: <code> 访问元数据 API
```

### S-02 配额阻断

```gherkin
GIVEN 套餐 maxEntities = 2
AND 该租户已有 2 个实体
WHEN 创建第 3 个实体
THEN 429
AND 错误码 QUOTA_EXCEEDED
```

### S-03 计量

```gherkin
GIVEN 租户 A 本月调用 10 次 apply
WHEN 查询用量
THEN 返回 apply=10
AND 按 period 汇总
```

### S-04 账单

```gherkin
GIVEN 本月实体数 50、调用 1000
WHEN 生成账单
THEN 账单行包含两项
AND 总额 = 各行之和
```

### S-05 支付账单

```gherkin
GIVEN 一张 ISSUED 账单
WHEN POST /api/admin/tenants/{code}/invoices/{id}/pay
THEN 账单状态变为 PAID
AND 重复支付幂等返回 PAID
```

### S-06 停用租户

```gherkin
GIVEN 租户状态为 SUSPENDED
WHEN 访问 /api/v1/*
THEN 403
AND 错误码 TENANT_INACTIVE
```

## 完成定义

- `./mvnw -q test` 全绿。
- 平台面不进入 L1–L5 的领域模型。
- 配额检查在用例入口统一执行，不散落在控制器。
