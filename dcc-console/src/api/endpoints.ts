import { adminRequest, downloadRequest, request, toQuery } from './client'
import type {
  ApplyResponse,
  ChangeRequestResponse,
  ConceptRequest,
  DdlScript,
  ExportCatalog,
  ExportCreateRequest,
  ExportJob,
  DecisionRequest,
  DescribeResponse,
  DictionaryRequest,
  EntityRequest,
  GenerateRequest,
  GenerateResponse,
  ImpactResponse,
  Invoice,
  Kind,
  ListEntry,
  ListResponse,
  MapRequest,
  MapResponse,
  MaterializationEntry,
  QualityRuleRequest,
  QualityRuleResponse,
  SearchResponse,
  TenantRow,
  VersionEntry,
} from './types'

const COLLECTION: Record<Kind, string> = {
  CONCEPT: 'concepts',
  DICTIONARY: 'dictionaries',
  ENTITY: 'entities',
}

const writeQuery = (message: string) => toQuery({ mode: 'CREATE', message })

export const api = {
  search(query: string, kinds: readonly Kind[], limit = 20): Promise<SearchResponse> {
    return request<SearchResponse>(`/search${toQuery({ query, kinds, limit })}`)
  },

  listConcepts(query = '', limit = 50): Promise<ListResponse<ListEntry>> {
    return request<ListResponse<ListEntry>>(`/concepts${toQuery({ query, limit })}`)
  },

  listDictionaries(query = '', limit = 50): Promise<ListResponse<ListEntry>> {
    return request<ListResponse<ListEntry>>(`/dictionaries${toQuery({ query, limit })}`)
  },

  listEntities(query = '', limit = 50): Promise<ListResponse<ListEntry>> {
    return request<ListResponse<ListEntry>>(`/entities${toQuery({ query, limit })}`)
  },

  listEntityVersions(code: string): Promise<ListResponse<VersionEntry>> {
    return request<ListResponse<VersionEntry>>(`/entities/${encodeURIComponent(code)}/versions`)
  },

  listMaterializations(application = ''): Promise<ListResponse<MaterializationEntry>> {
    return request<ListResponse<MaterializationEntry>>(`/materializations${toQuery({ application })}`)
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

  exportCatalog(): Promise<ExportCatalog> {
    return request<ExportCatalog>('/exports/catalog')
  },

  createExport(payload: ExportCreateRequest): Promise<ExportJob> {
    return request<ExportJob>('/exports', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  listExports(): Promise<ExportJob[]> {
    return request<ExportJob[]>('/exports')
  },

  downloadExport(id: string): Promise<Blob> {
    return downloadRequest(`/exports/${encodeURIComponent(id)}/file`)
  },

  listDdlScripts(applicationCode = '', targetRef = ''): Promise<DdlScript[]> {
    return request<DdlScript[]>(`/ddl-scripts${toQuery({ applicationCode, targetRef })}`)
  },

  impact(kind: Kind, code: string, change: string): Promise<ImpactResponse> {
    return request<ImpactResponse>(`/impact${toQuery({ kind, code, change })}`)
  },

  listQualityRules(): Promise<QualityRuleResponse[]> {
    return request<QualityRuleResponse[]>('/quality-rules')
  },

  createQualityRule(payload: QualityRuleRequest): Promise<QualityRuleResponse> {
    return request<QualityRuleResponse>('/quality-rules', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  deleteQualityRule(id: string): Promise<void> {
    return request<void>(`/quality-rules/${encodeURIComponent(id)}`, { method: 'DELETE' })
  },

  listChangeRequests(status = ''): Promise<ChangeRequestResponse[]> {
    return request<ChangeRequestResponse[]>(`/change-requests${toQuery({ status })}`)
  },

  decideChangeRequest(id: string, action: 'approve' | 'reject', payload: DecisionRequest): Promise<ChangeRequestResponse> {
    return request<ChangeRequestResponse>(`/change-requests/${encodeURIComponent(id)}/${action}`, {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  listTenants(): Promise<TenantRow[]> {
    return adminRequest<TenantRow[]>('/tenants')
  },

  createTenant(payload: { code: string; name: string; planCode: string }): Promise<TenantRow> {
    return adminRequest<TenantRow>('/tenants', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  tenantUsage(code: string, period = ''): Promise<Record<string, number>> {
    return adminRequest<Record<string, number>>(
      `/tenants/${encodeURIComponent(code)}/usage${toQuery({ period })}`,
    )
  },

  generateInvoice(code: string, period = ''): Promise<Invoice> {
    return adminRequest<Invoice>(
      `/tenants/${encodeURIComponent(code)}/invoices${toQuery({ period })}`,
      { method: 'POST' },
    )
  },

  listInvoices(code: string): Promise<Invoice[]> {
    return adminRequest<Invoice[]>(`/tenants/${encodeURIComponent(code)}/invoices`)
  },

  payInvoice(code: string, invoiceId: string): Promise<Invoice> {
    return adminRequest<Invoice>(
      `/tenants/${encodeURIComponent(code)}/invoices/${encodeURIComponent(invoiceId)}/pay`,
      { method: 'POST' },
    )
  },
}
