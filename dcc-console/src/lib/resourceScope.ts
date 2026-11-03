export type ScopedResourceField =
  | 'environmentId'
  | 'applicationId'
  | 'environmentCode'
  | 'applicationCode'

interface StorageReader {
  getItem(key: string): string | null
}

interface StorageWriter extends StorageReader {
  setItem(key: string, value: string): void
  removeItem(key: string): void
}

const LEGACY_SCOPE_KEYS = [
  'dcc.environmentId',
  'dcc.applicationId',
  'dcc.environmentCode',
  'dcc.applicationCode',
]

/** 资源和选择按 `tenant + subject` 隔离；缺少身份时不读写任何全局 key。 */
export function scopedStorageKey(
  tenant: string | null,
  subject: string | null,
  field: ScopedResourceField,
): string | null {
  if (!tenant || !subject) return null
  return `dcc.v2.${encodeURIComponent(tenant)}.${encodeURIComponent(subject)}.${field}`
}

export function readScopedNumber(
  storage: StorageReader,
  tenant: string | null,
  subject: string | null,
  field: ScopedResourceField,
): number | null {
  const key = scopedStorageKey(tenant, subject, field)
  if (!key) return null
  const raw = storage.getItem(key)
  if (!raw) return null
  const parsed = Number(raw)
  return Number.isFinite(parsed) ? parsed : null
}

export function readScopedString(
  storage: StorageReader,
  tenant: string | null,
  subject: string | null,
  field: ScopedResourceField,
): string | null {
  const key = scopedStorageKey(tenant, subject, field)
  return key ? storage.getItem(key) : null
}

export function writeScopedString(
  storage: StorageWriter,
  tenant: string | null,
  subject: string | null,
  field: ScopedResourceField,
  value: string | null,
): void {
  const key = scopedStorageKey(tenant, subject, field)
  if (!key) return
  if (value === null) storage.removeItem(key)
  else storage.setItem(key, value)
}

export function clearScopedSelection(
  storage: StorageWriter,
  tenant: string | null,
  subject: string | null,
): void {
  for (const field of ['environmentId', 'applicationId', 'environmentCode', 'applicationCode'] as const) {
    writeScopedString(storage, tenant, subject, field, null)
  }
}

/** 旧版本把选择存成全局 key；这些值不能迁移到新身份，直接删除。 */
export function clearLegacyScopeKeys(storage: StorageWriter): void {
  for (const key of LEGACY_SCOPE_KEYS) storage.removeItem(key)
}

/** 请求头里的 scope 只来自当前会话已选中的编码，不读取其他身份的缓存。 */
export function scopeHeader(
  environmentCode: string | null,
  applicationCode: string | null,
): string | null {
  const scope = [
    environmentCode ? `environment=${environmentCode}` : null,
    applicationCode ? `application=${applicationCode}` : null,
  ].filter(Boolean)
  return scope.length > 0 ? scope.join(';') : null
}
