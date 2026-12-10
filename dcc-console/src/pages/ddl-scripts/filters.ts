import type { DdlScript } from '../../api/types'

export interface DdlScriptFilters {
  applicationCode: string
  targetRef: string
  requiresReviewOnly: boolean
}

export type ReviewTone = 'amber' | 'slate'

export interface ReviewBadgeView {
  label: string
  tone: ReviewTone
}

export const EMPTY_DDL_FILTERS: DdlScriptFilters = {
  applicationCode: '',
  targetRef: '',
  requiresReviewOnly: false,
}

/** 应用编码精确匹配；目标引用做大小写不敏感的子串匹配；复核开关只放行 requiresReview=true。 */
export function filterDdlScripts(
  scripts: readonly DdlScript[],
  filters: DdlScriptFilters,
): DdlScript[] {
  const applicationCode = filters.applicationCode.trim()
  const targetRef = filters.targetRef.trim().toLowerCase()
  return scripts.filter((script) => {
    if (applicationCode && script.applicationCode !== applicationCode) return false
    if (targetRef && !script.targetRef.toLowerCase().includes(targetRef)) return false
    if (filters.requiresReviewOnly && !script.requiresReview) return false
    return true
  })
}

/** 应用下拉口径：导出目录里的应用 + 历史脚本里出现过的应用，去重排序。 */
export function applicationOptions(
  catalogApplications: readonly string[],
  scripts: readonly DdlScript[],
): string[] {
  return [...new Set([
    ...catalogApplications,
    ...scripts.map((script) => script.applicationCode),
  ])].filter(Boolean).sort()
}

export function reviewBadge(requiresReview: boolean): ReviewBadgeView {
  return requiresReview
    ? { label: '需人工复核', tone: 'amber' }
    : { label: '无需复核', tone: 'slate' }
}

export function scriptTransition(script: Pick<DdlScript, 'fromVersion' | 'toVersion'>): string {
  return `${script.fromVersion ?? '—'} → ${script.toVersion}`
}
