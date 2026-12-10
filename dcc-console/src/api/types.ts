/** Wire types mirror dcc-client records exactly; no domain rules live here. */

export type Kind = 'CONCEPT' | 'DICTIONARY' | 'ENTITY'

export interface SearchHit {
  kind: Kind
  code: string
  name: string
  summary: string
  status: string
  usageCount: number
  score: number
}

export interface SearchResponse {
  results: SearchHit[]
}

/** GET /api/v1/{concepts,dictionaries,entities,materializations} 的共用载体。 */
export interface ListResponse<T> {
  items: T[]
  results: T[]
}

export interface ListEntry {
  kind: Kind
  code: string
  name: string
  status: string
  version: string | null
  summary: string | null
  usageCount: number
}

export interface VersionEntry {
  code: string
  version: string
  name: string
  status: string
  description: string | null
}

/** Optional L3 placement; the console only renders and forwards these values. */
export interface ShardingRequest {
  databaseCount: number
  tableCountPerDatabase: number
  keyField: string
  namePattern?: string | null
}

export interface PartitioningRequest {
  keyField: string
  type: 'HASH' | 'RANGE' | 'LIST'
  count?: number | null
  interval?: string | null
  values?: string[] | null
}

export interface PlacementRequest {
  sharding?: ShardingRequest | null
  partitioning?: PartitioningRequest | null
}

export interface MaterializationEntry {
  id: string
  entityCode: string
  entityVersion: string
  applicationCode: string
  targetKind: string
  targetName: string
  placement?: PlacementRequest | null
}

export interface EnumValue {
  code: string
  label: string
}

export interface DictionaryRef {
  code: string
  dataType: string
  required: boolean
  length: number | null
  precision: number | null
  scale: number | null
  pattern: string | null
  enumValues: EnumValue[]
  sensitivity: string
  status: string
}

export interface FieldView {
  code: string
  name: string
  dictionaryCode: string | null
  dataType: string
  required: boolean
  length: number | null
  precision: number | null
  scale: number | null
  sensitivity: string
  identity: boolean
  derivedExpression: string | null
  dictionary: DictionaryRef | null
}

export interface DescribeResponse {
  kind: Kind
  code: string
  name: string
  status: string
  version: string | null
  description: string | null
  aliases: string[]
  fields: FieldView[]
  references: DictionaryRef[]
}

export interface ApplyResponse {
  code: string
  version: string | null
  status: string
  changeKind: string | null
  changeRequestId: string | null
}

export interface Violation {
  code: string
  path: string
  message: string
  fix: string
}

export interface ValidateResponse {
  valid: boolean
  changeKind: string | null
  violations: Violation[]
  warnings: string[]
}

export interface ConceptRequest {
  code: string
  name: string
  definition?: string
  aliases?: string[]
  domainCode?: string
  owner?: string
  sensitivity?: string
}

export interface DictionaryRequest {
  code: string
  name: string
  dataType: string
  length?: number | null
  precision?: number | null
  scale?: number | null
  required?: boolean
  pattern?: string
  enumValues?: EnumValue[]
  sensitivity?: string
}

export interface FieldRequest {
  code: string
  name: string
  dictionaryCode?: string
  inlineType?: string
  required?: boolean
  identity?: boolean
  length?: number | null
  precision?: number | null
  scale?: number | null
  sensitivity?: string
  derivedExpression?: string
  description?: string
}

export interface EntityRequest {
  code: string
  conceptCode: string
  name?: string
  description?: string
  extendsCode?: string
  version?: string
  baseVersion?: string
  fields?: FieldRequest[]
  addFields?: FieldRequest[]
  removeFields?: string[]
}

export interface FieldMappingRequest {
  fieldCode: string
  targetField: string
  length?: number | null
  precision?: number | null
  scale?: number | null
  masking?: string
  nullable?: boolean
}

export interface MapRequest {
  entityCode: string
  entityVersion: string
  applicationCode: string
  targetKind: string
  targetName: string
  fieldMappings: FieldMappingRequest[]
  omittedFields?: { fieldCode: string; reason: string }[]
  dialectCode?: string
  placement?: PlacementRequest | null
}

export interface MapResponse {
  materializationId: string
  artifacts: { kind: string; ref: string; contentHash: string }[]
}

export interface GenerateRequest {
  entityCode: string
  entityVersion: string
  applicationCode: string
  targetKind: string
  targetName: string
  format: string
}

export interface GeneratedFile {
  name: string
  mediaType: string
  content: string
  sha256: string
}

export interface GenerateResponse {
  modelRef: string
  files: GeneratedFile[]
}

export interface ImpactResponse {
  total: number
  impacts: {
    kind: string
    code: string
    field: string | null
    reason: string
    severity: string
  }[]
}

/** Export wire types (GET/POST /api/v1/exports). */
export interface ExportCatalog {
  types: { type: string; formats: string[]; dialects: string[]; templateCode: string; description?: string }[]
  formats: { format: string; extension: string; mediaType: string }[]
  templates: { code: string; type: string; formats: string[] }[]
  applications: { code: string; materializations: number }[]
  counts: { dictionaries: number; entities: number; apis: number }
}

/** GET /api/v1/ddl-scripts 的只读迁移历史条目。 */
export interface DdlScript {
  scriptVersion: string
  description: string
  applicationCode: string
  targetRef: string
  entityCode: string
  fromVersion: string | null
  toVersion: string
  dialectCode: string
  script: string
  checksum: string
  requiresReview: boolean
  createdAt: string
}

export interface ExportCreateRequest {
  type: string
  format: string
  dialect?: string
  templateCode?: string
  applicationCode?: string
  codes?: string[]
}

export interface ExportJob {
  exportId: string
  type: string
  format: string
  dialectCode: string
  templateCode: string
  applicationCode: string | null
  codes: string[]
  all: boolean
  status: string
  fileName: string | null
  error: string | null
  createdAt: string
}

export interface ErrorResponse {
  code: string
  message: string
  details: Record<string, unknown> | null
  traceId: string | null
}

/** Governance wire types (dcc-client records). */
export interface QualityRuleRequest {
  code?: string
  scope: string
  target: string
  type: string
  severity: string
  params: Record<string, unknown>
}

export interface QualityRuleResponse {
  id: string
  code: string
  scope: string
  target: string
  type: string
  severity: string
  expression: string
}

export interface ChangeRequestResponse {
  id: string
  target: string
  targetType: string
  changeKind: string
  status: string
  diffSummary: string | null
  requestedBy: string | null
  decidedBy: string | null
}

export interface DecisionRequest {
  actor: string
  note: string
}

/** Platform wire types (/api/admin). */
export interface TenantRow {
  code: string
  name: string
  status: string
  planCode: string
}

export interface InvoiceLine {
  metric: string
  quantity: number
  unitPriceCents: number
  amountCents: number
}

export interface Invoice {
  id: string
  tenantCode: string
  period: string
  lines: InvoiceLine[]
  totalCents: number
  status: string
}
