import type { MapRequest, MapResponse } from './types'

export interface MaterializationRecord {
  request: MapRequest
  response: MapResponse
  createdAt: string
}

const STORAGE_KEY = 'dcc-console.materializations'

function read(): MaterializationRecord[] {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    if (!raw) return []
    const parsed: unknown = JSON.parse(raw)
    return Array.isArray(parsed) ? (parsed as MaterializationRecord[]) : []
  } catch {
    return []
  }
}

let records = read()

export function listMaterializations(): MaterializationRecord[] {
  return records
}

export function rememberMaterialization(request: MapRequest, response: MapResponse): void {
  records = [{ request, response, createdAt: new Date().toISOString() }, ...records]
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(records))
  } catch {
    // 隐私模式下 sessionStorage 不可用时，仅保留内存中的本次会话记录
  }
}
