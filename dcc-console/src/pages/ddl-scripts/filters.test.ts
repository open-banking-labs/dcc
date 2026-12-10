import { describe, expect, it } from 'vitest'
import type { DdlScript } from '../../api/types'
import {
  EMPTY_DDL_FILTERS,
  applicationOptions,
  filterDdlScripts,
  reviewBadge,
  scriptTransition,
} from './filters'

function script(overrides: Partial<DdlScript>): DdlScript {
  return {
    scriptVersion: 'V001',
    description: 'CREATE: CREATE TABLE crm.customer',
    applicationCode: 'crm',
    targetRef: 'crm.customer',
    entityCode: 'customer',
    fromVersion: null,
    toVersion: '1.0.0',
    dialectCode: 'POSTGRESQL',
    script: 'CREATE TABLE crm.customer ();',
    checksum: 'sha256:abc',
    requiresReview: false,
    createdAt: '2026-12-09T10:00:00Z',
    ...overrides,
  }
}

const scripts = [
  script({}),
  script({
    scriptVersion: 'V002',
    applicationCode: 'crm',
    targetRef: 'crm.customer_history',
    fromVersion: '1.0.0',
    toVersion: '1.1.0',
    requiresReview: true,
    description: 'ALTER: HASH 分区数 4 -> 8 需人工复核',
  }),
  script({
    scriptVersion: 'V001',
    applicationCode: 'oms',
    targetRef: 'oms.order',
    entityCode: 'order',
    requiresReview: true,
  }),
]

describe('filterDdlScripts', () => {
  it('returns every script when filters are blank', () => {
    expect(filterDdlScripts(scripts, EMPTY_DDL_FILTERS)).toHaveLength(3)
  })

  it('matches application exactly and target ref as a case-insensitive substring', () => {
    const result = filterDdlScripts(scripts, {
      applicationCode: 'crm',
      targetRef: 'CUSTOMER',
      requiresReviewOnly: false,
    })
    expect(result.map((item) => `${item.targetRef}/${item.scriptVersion}`)).toEqual([
      'crm.customer/V001',
      'crm.customer_history/V002',
    ])
  })

  it('keeps only requiresReview rows when the toggle is on', () => {
    const result = filterDdlScripts(scripts, {
      applicationCode: '',
      targetRef: '',
      requiresReviewOnly: true,
    })
    expect(result.map((item) => item.scriptVersion)).toEqual(['V002', 'V001'])
    expect(result.every((item) => item.requiresReview)).toBe(true)
  })

  it('combines application and review filters', () => {
    const result = filterDdlScripts(scripts, {
      applicationCode: 'oms',
      targetRef: '',
      requiresReviewOnly: true,
    })
    expect(result).toHaveLength(1)
    expect(result[0].targetRef).toBe('oms.order')
  })

  it('returns an empty list when nothing matches', () => {
    expect(filterDdlScripts(scripts, {
      applicationCode: 'absent',
      targetRef: '',
      requiresReviewOnly: false,
    })).toEqual([])
  })
})

describe('applicationOptions', () => {
  it('merges catalog and script applications, deduplicating and sorting', () => {
    expect(applicationOptions(['oms', 'crm'], scripts)).toEqual(['crm', 'oms'])
    expect(applicationOptions([], [script({ applicationCode: 'billing' })])).toEqual(['billing'])
  })
})

describe('reviewBadge', () => {
  it('uses an amber 需人工复核 badge only for flagged scripts', () => {
    expect(reviewBadge(true)).toEqual({ label: '需人工复核', tone: 'amber' })
    expect(reviewBadge(false)).toEqual({ label: '无需复核', tone: 'slate' })
  })
})

describe('scriptTransition', () => {
  it('renders create scripts without a from version', () => {
    expect(scriptTransition({ fromVersion: null, toVersion: '1.0.0' })).toBe('— → 1.0.0')
    expect(scriptTransition({ fromVersion: '1.0.0', toVersion: '1.1.0' })).toBe('1.0.0 → 1.1.0')
  })
})
