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

export interface ErrorResponse {
  code: string
  message: string
  details: Record<string, unknown> | null
  traceId: string | null
}
