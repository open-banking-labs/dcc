import type { ErrorResponse } from './types'

const ERROR_LABELS: Record<string, string> = {
  VALIDATION_FAILED: '输入校验失败',
  NOT_FOUND: '未找到目标定义',
  CODE_DUPLICATE: '编码已存在',
  CONFLICT: '存在并发冲突',
  UNAUTHORIZED: '未登录或 token 失效',
  FORBIDDEN: '无权限',
  TENANT_INACTIVE: '租户已停用',
  QUOTA_EXCEEDED: '超出配额',
  RATE_LIMITED: '请求过于频繁',
  CONCEPT_REFERENCED: '概念仍被引用',
  DICTIONARY_REFERENCED: '字典项仍被引用',
  DICTIONARY_TYPE_INVALID: '类型与约束不匹配',
  FIELD_DICTIONARY_MISSING: '字段缺少类型来源',
  CONSTRAINT_LOOSER: '约束比上游更松',
  SENSITIVITY_LOWERED: '敏感级别低于上游',
  MASKING_MISSING: '缺少脱敏配置',
  EXTENDS_CYCLE: '实体继承成环',
  IDENTITY_AMBIGUOUS: '主键字段不唯一',
  FIELD_CODE_IMMUTABLE: '字段编码不可变更',
  IDENTITY_FIELD_INVALID: '主键字段不合法',
  FIELD_TYPE_AMBIGUOUS: '字段类型来源不明确',
  BREAKING_REQUIRES_APPROVAL: '破坏性变更待审批',
  APPROVAL_PENDING: '审批尚未完成',
  REQUIRED_FIELD_UNMAPPED: '必填字段未映射',
  TARGET_DUPLICATE: '目标已存在',
  TARGET_TYPE_NARROWED: '目标类型被收窄',
  FK_TARGET_MISSING: '外键目标不存在',
  ARTIFACT_READ_ONLY: '载体为只读',
  DRIFT_DETECTED: '检测到漂移',
  GENERATION_FAILED: '生成失败',
  NETWORK_ERROR: '无法连接后端服务',
}

export function errorLabel(code: string): string {
  return ERROR_LABELS[code] ?? '请求失败'
}

export class ApiError extends Error {
  readonly code: string
  readonly details: Record<string, unknown> | null
  readonly traceId: string | null
  readonly status: number

  constructor(input: {
    code: string
    message: string
    details?: Record<string, unknown> | null
    traceId?: string | null
    status?: number
  }) {
    super(input.message)
    this.name = 'ApiError'
    this.code = input.code
    this.details = input.details ?? null
    this.traceId = input.traceId ?? null
    this.status = input.status ?? 0
  }

  static from(status: number, body: unknown, rawText: string): ApiError {
    if (body && typeof body === 'object') {
      const candidate = body as Partial<ErrorResponse>
      if (typeof candidate.code === 'string' && typeof candidate.message === 'string') {
        return new ApiError({
          code: candidate.code,
          message: candidate.message,
          details: (candidate.details as Record<string, unknown> | null) ?? null,
          traceId: typeof candidate.traceId === 'string' ? candidate.traceId : null,
          status,
        })
      }
    }
    return new ApiError({
      code: `HTTP_${status}`,
      message: rawText.trim() || `后端返回 HTTP ${status}`,
      status,
    })
  }
}

export type QueryValue = string | number | boolean | null | undefined | readonly string[]

export function toQuery(params: Record<string, QueryValue>): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined || value === '') continue
    if (Array.isArray(value)) {
      for (const item of value) search.append(key, item)
    } else {
      search.set(key, String(value))
    }
  }
  const encoded = search.toString()
  return encoded ? `?${encoded}` : ''
}

const API_ROOT = '/api/v1'
const ADMIN_ROOT = '/api/admin'

export function authorizationHeader(): Record<string, string> {
  const token = typeof localStorage === 'undefined' ? null : localStorage.getItem('dcc.token')
  return token?.trim() ? { Authorization: `Bearer ${token.trim()}` } : {}
}

export async function request<T>(path: string, init: RequestInit = {}, root: string = API_ROOT): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${root}${path}`, {
      ...init,
      headers: {
        'Content-Type': 'application/json',
        ...authorizationHeader(),
        ...init.headers,
      },
    })
  } catch (cause) {
    throw new ApiError({
      code: 'NETWORK_ERROR',
      message: cause instanceof Error ? cause.message : '网络请求失败',
    })
  }

  const rawText = await response.text()
  let body: unknown = null
  if (rawText) {
    try {
      body = JSON.parse(rawText) as unknown
    } catch {
      // 非 JSON 响应交给 ApiError.from 作为原始文本展示
    }
  }
  if (response.status === 401) {
    const apiError = ApiError.from(response.status, body, rawText)
    // 401 只提示，不清空用户保存的 token（可能只需换一个有效 token）。
    throw new ApiError({
      code: 'UNAUTHORIZED',
      message: '未登录或 token 失效',
      details: apiError.details,
      traceId: apiError.traceId,
      status: response.status,
    })
  }
  if (!response.ok) throw ApiError.from(response.status, body, rawText)
  return body as T
}

/** Binary download; keeps the same error model and Bearer token as JSON requests. */
export async function downloadRequest(path: string, root: string = API_ROOT): Promise<Blob> {
  let response: Response
  try {
    response = await fetch(`${root}${path}`, { headers: authorizationHeader() })
  } catch (cause) {
    throw new ApiError({
      code: 'NETWORK_ERROR',
      message: cause instanceof Error ? cause.message : '网络请求失败',
    })
  }
  if (!response.ok) {
    const rawText = await response.text()
    let body: unknown = null
    try {
      body = JSON.parse(rawText) as unknown
    } catch {
      // 非 JSON 响应交给 ApiError.from 作为原始文本展示
    }
    throw ApiError.from(response.status, body, rawText)
  }
  return response.blob()
}

/** 运营台走 /api/admin，其余接口走 /api/v1；错误解析与 v1 共用。 */
export function adminRequest<T>(path: string, init: RequestInit = {}): Promise<T> {
  return request<T>(path, init, ADMIN_ROOT)
}
