import { request, toQuery } from './client'
import type {
  ApplyResponse,
  ConceptRequest,
  DescribeResponse,
  DictionaryRequest,
  EntityRequest,
  GenerateRequest,
  GenerateResponse,
  ImpactResponse,
  Kind,
  MapRequest,
  MapResponse,
  SearchHit,
  SearchResponse,
} from './types'

const COLLECTION: Record<Kind, string> = {
  CONCEPT: 'concepts',
  DICTIONARY: 'dictionaries',
  ENTITY: 'entities',
}

const writeQuery = (message: string) => toQuery({ mode: 'CREATE', message })

export const api = {
  search(query: string, kinds: readonly Kind[], limit = 20): Promise<SearchResponse> {
    return request<SearchResponse>(`/search${toQuery({ q: query, kinds, limit })}`)
  },

  describe(kind: Kind, code: string, version?: string): Promise<DescribeResponse> {
    return request<DescribeResponse>(
      `/${COLLECTION[kind]}/${encodeURIComponent(code)}${toQuery({ version })}`,
    )
  },

  createConcept(payload: ConceptRequest): Promise<ApplyResponse> {
    return request<ApplyResponse>(`/concepts${writeQuery('console: create concept')}`, {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  createDictionary(payload: DictionaryRequest): Promise<ApplyResponse> {
    return request<ApplyResponse>(`/dictionaries${writeQuery('console: create dictionary')}`, {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  createEntity(payload: EntityRequest): Promise<ApplyResponse> {
    return request<ApplyResponse>(`/entities${writeQuery('console: create entity')}`, {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  materialize(payload: MapRequest): Promise<MapResponse> {
    return request<MapResponse>('/materializations', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  generate(payload: GenerateRequest): Promise<GenerateResponse> {
    return request<GenerateResponse>('/generate', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  impact(kind: Kind, code: string, change: string): Promise<ImpactResponse> {
    return request<ImpactResponse>(`/impact${toQuery({ kind, code, change })}`)
  },
}

/**
 * 后端只有检索接口，没有列表接口。用单字符宽泛检索汇总同一 kind 的定义，
 * 再按 code 去重，让列表页能展示全部已录入对象。
 */
const BROAD_QUERIES = 'abcdefghijklmnopqrstuvwxyz0123456789._-'.split('')

export async function listByKind(kind: Kind): Promise<SearchHit[]> {
  const batches = await Promise.all(
    BROAD_QUERIES.map((query) => api.search(query, [kind], 100)),
  )
  const unique = new Map<string, SearchHit>()
  for (const batch of batches) {
    for (const hit of batch.results) unique.set(hit.code, hit)
  }
  return [...unique.values()].sort((a, b) => a.code.localeCompare(b.code))
}
