import type { ExportJob } from '../../api/types'

export const TYPE_LABELS: Record<string, string> = {
  API_DOC: '接口文档',
  DICTIONARY: '数据字典',
  DDL: '表结构',
}

export const FORMAT_LABELS: Record<string, string> = {
  MARKDOWN: 'Markdown',
  HTML: 'HTML',
  DOCX: 'Word',
  XLSX: 'Excel',
  SQL: 'SQL',
}

export type Tone = 'slate' | 'green' | 'amber' | 'red' | 'blue'

export const STATUS_TONES: Record<string, Tone> = {
  PENDING: 'amber',
  RUNNING: 'blue',
  SUCCEEDED: 'green',
  FAILED: 'red',
}

export function label(value: string, dictionary: Record<string, string>): string {
  return dictionary[value] ?? value
}

export function scopeSummary(job: ExportJob): string {
  if (job.all) return '整个租户'
  if (job.applicationCode) return `按应用 · ${job.applicationCode}`
  if (job.codes.length > 0) return `选中 code · ${job.codes.join(', ')}`
  return '—'
}
