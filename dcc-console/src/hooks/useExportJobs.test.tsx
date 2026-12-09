import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { ExportJob } from '../api/types'
import { useExportJobs, type ExportJobsState } from './useExportJobs'

function jsonResponse(status: number, body: unknown): Response {
  const raw = JSON.stringify(body)
  return {
    ok: status >= 200 && status < 300,
    status,
    text: async () => raw,
  } as unknown as Response
}

function job(status: string, exportId = 'job-1'): ExportJob {
  return {
    exportId,
    type: 'DICTIONARY',
    format: 'EXCEL',
    dialectCode: '',
    templateCode: 'dictionary.xlsx',
    applicationCode: null,
    codes: [],
    all: true,
    status,
    fileName: status === 'SUCCEEDED' ? 'dictionary.xlsx' : null,
    error: null,
    createdAt: '2026-01-01T00:00:00Z',
  }
}

describe('useExportJobs', () => {
  let container: HTMLDivElement
  let root: Root
  let latest: ExportJobsState | null
  let snapshot: ExportJob[]
  let fetchMock: ReturnType<typeof vi.fn>

  function Harness() {
    latest = useExportJobs()
    return null
  }

  async function flush() {
    await act(async () => {
      for (let index = 0; index < 10; index += 1) await Promise.resolve()
    })
  }

  async function renderHook() {
    await act(async () => {
      root.render(<Harness />)
    })
    await flush()
  }

  async function advance(ms: number) {
    await act(async () => {
      await vi.advanceTimersByTimeAsync(ms)
    })
    await flush()
  }

  beforeEach(() => {
    ;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
    vi.useFakeTimers()
    latest = null
    fetchMock = vi.fn()
    fetchMock.mockImplementation(async () => jsonResponse(200, snapshot))
    vi.stubGlobal('fetch', fetchMock)

    container = document.createElement('div')
    document.body.appendChild(container)
    root = createRoot(container)
  })

  afterEach(async () => {
    await act(async () => {
      root.unmount()
    })
    container.remove()
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('polls every 2 seconds while a job is PENDING or RUNNING, then stops', async () => {
    snapshot = [job('PENDING')]
    await renderHook()
    expect(latest?.data.map((item) => item.status)).toEqual(['PENDING'])
    // 首次快照为 PENDING 时，active 由 false 变 true 会让 effect 再取一次快照。
    const settled = fetchMock.mock.calls.length
    expect(settled).toBeGreaterThanOrEqual(1)

    snapshot = [job('RUNNING')]
    await advance(2000)
    expect(latest?.data.map((item) => item.status)).toEqual(['RUNNING'])
    expect(fetchMock).toHaveBeenCalledTimes(settled + 1)

    snapshot = [job('SUCCEEDED')]
    await advance(2000)
    await flush()
    expect(latest?.data.map((item) => item.status)).toEqual(['SUCCEEDED'])
    // 状态从活跃变为终态时，effect 会再做一次收尾加载；之后必须停止轮询。
    const afterSucceeded = fetchMock.mock.calls.length
    expect(afterSucceeded).toBeGreaterThan(settled + 1)

    await advance(10000)
    expect(fetchMock).toHaveBeenCalledTimes(afterSucceeded)
  })

  it('does not poll when the first snapshot has no active jobs', async () => {
    snapshot = [job('SUCCEEDED')]
    await renderHook()
    expect(fetchMock).toHaveBeenCalledTimes(1)

    await advance(10000)
    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(latest?.loading).toBe(false)
  })

  it('reload refetches immediately and starts polling when the new job is active', async () => {
    snapshot = [job('SUCCEEDED', 'job-1')]
    await renderHook()
    const settled = fetchMock.mock.calls.length

    snapshot = [job('PENDING', 'job-2')]
    await act(async () => {
      latest?.reload()
    })
    await flush()

    expect(latest?.data.map((item) => item.exportId)).toEqual(['job-2'])
    const afterReload = fetchMock.mock.calls.length
    expect(afterReload).toBeGreaterThan(settled)

    await advance(2000)
    expect(fetchMock.mock.calls.length).toBeGreaterThan(afterReload)
  })
})
