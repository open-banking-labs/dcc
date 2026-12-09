import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, request } from './client'

function jsonResponse(status: number, body: unknown): Response {
  const raw = JSON.stringify(body)
  return {
    ok: status >= 200 && status < 300,
    status,
    text: async () => raw,
  } as unknown as Response
}

type FetchMock = ReturnType<typeof vi.fn>

describe('api client', () => {
  let fetchMock: FetchMock

  beforeEach(() => {
    localStorage.clear()
    fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    localStorage.clear()
  })

  it('adds the stored bearer token to JSON requests', async () => {
    localStorage.setItem('dcc.token', '  token-123  ')
    fetchMock.mockResolvedValue(jsonResponse(200, { results: [] }))

    await request('/search')

    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toBe('/api/v1/search')
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer token-123')
  })

  it('sends no Authorization header when no token is stored', async () => {
    fetchMock.mockResolvedValue(jsonResponse(200, {}))

    await request('/concepts')

    const [, init] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect((init.headers as Record<string, string>).Authorization).toBeUndefined()
  })

  it('maps a 401 to UNAUTHORIZED and keeps the stored token (current behaviour)', async () => {
    localStorage.setItem('dcc.token', 'stale-token')
    fetchMock.mockResolvedValue(
      jsonResponse(401, {
        code: 'TOKEN_EXPIRED',
        message: 'token expired',
        details: { reason: 'expired' },
        traceId: 'trace-401',
      }),
    )

    const caught = await request('/concepts').catch((error: unknown) => error)

    expect(caught).toBeInstanceOf(ApiError)
    const error = caught as ApiError
    expect(error.code).toBe('UNAUTHORIZED')
    expect(error.message).toBe('未登录或 token 失效')
    expect(error.status).toBe(401)
    expect(error.details).toEqual({ reason: 'expired' })
    expect(error.traceId).toBe('trace-401')
    // 现有实现只提示 401、不清 token；这里锁定行为，避免后续静默改变登录语义。
    expect(localStorage.getItem('dcc.token')).toBe('stale-token')
  })

  it('parses an error body {code,message,details} into ApiError', async () => {
    fetchMock.mockResolvedValue(
      jsonResponse(422, {
        code: 'VALIDATION_FAILED',
        message: '字段 code 非法',
        details: { field: 'code' },
        traceId: 'trace-422',
      }),
    )

    const caught = await request('/concepts', { method: 'POST' }).catch((error: unknown) => error)

    expect(caught).toBeInstanceOf(ApiError)
    const error = caught as ApiError
    expect(error.name).toBe('ApiError')
    expect(error.code).toBe('VALIDATION_FAILED')
    expect(error.message).toBe('字段 code 非法')
    expect(error.details).toEqual({ field: 'code' })
    expect(error.traceId).toBe('trace-422')
    expect(error.status).toBe(422)
  })
})
