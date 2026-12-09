import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { api } from '../../api/endpoints'
import type { FieldView, FieldMappingRequest, MapRequest, MapResponse, MaterializationEntry, PlacementRequest } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { AsyncView } from '../../components/AsyncView'
import { Badge, Button, Column, DataTable, Field, Hint, PageHeader, Panel, SelectInput, TextInput } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'

const TARGET_KINDS = ['TABLE', 'API', 'MESSAGE']
const MASKINGS = ['NONE', 'PARTIAL', 'FULL', 'HASH']
const PARTITION_TYPES = ['HASH', 'RANGE', 'LIST'] as const
type PartitionType = (typeof PARTITION_TYPES)[number]

interface MappingRow {
  fieldCode: string
  targetField: string
  length: string
  precision: string
  scale: string
  masking: string
  nullable: boolean
}

const EMPTY_ROW: MappingRow = {
  fieldCode: '', targetField: '', length: '', precision: '', scale: '', masking: 'NONE', nullable: false,
}

const EMPTY_FORM = {
  entityCode: '',
  entityVersion: '',
  applicationCode: '',
  targetKind: 'TABLE',
  targetName: '',
  dialect: 'POSTGRESQL',
  shardingEnabled: false,
  partitioningEnabled: false,
  databaseCount: '1',
  tableCountPerDatabase: '1',
  shardKey: '',
  namePattern: '{base}_{db}_{table}',
  partitionType: 'HASH' as PartitionType,
  partitionKey: '',
  partitionCount: '4',
  interval: '',
  values: '',
  mappings: [] as MappingRow[],
}

function optionalNumber(value: string): number | null {
  if (!value.trim()) return null
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : null
}

function positiveInteger(value: string): number | null {
  if (!/^\d+$/.test(value.trim())) return null
  const parsed = Number(value)
  return parsed > 0 ? parsed : null
}

function validatePlacement(form: typeof EMPTY_FORM): string | null {
  if (form.shardingEnabled) {
    if (positiveInteger(form.databaseCount) === null) return '启用分库分表时，库数必须为正整数'
    if (positiveInteger(form.tableCountPerDatabase) === null) return '启用分库分表时，每库表数必须为正整数'
    if (!form.shardKey.trim()) return '启用分库分表时，分片键必填'
  }
  if (form.partitioningEnabled) {
    if (!form.partitionKey.trim()) return '启用分区时，分区键必填'
    if (form.partitionType === 'HASH' && positiveInteger(form.partitionCount) === null) {
      return 'HASH 分区数量必须为正整数'
    }
    if (form.partitionType === 'RANGE' && !form.interval.trim()) return 'RANGE 分区区间必填'
    if (form.partitionType === 'LIST' && !form.values.split(',').some((value) => value.trim())) {
      return 'LIST 分区值列表必填'
    }
  }
  return null
}

function buildPlacement(form: typeof EMPTY_FORM): PlacementRequest | null {
  const sharding = form.shardingEnabled ? {
    databaseCount: Number(form.databaseCount),
    tableCountPerDatabase: Number(form.tableCountPerDatabase),
    keyField: form.shardKey.trim(),
    namePattern: form.namePattern.trim() || undefined,
  } : null
  const partitioning = form.partitioningEnabled ? {
    keyField: form.partitionKey.trim(),
    type: form.partitionType,
    count: form.partitionType === 'HASH' ? Number(form.partitionCount) : undefined,
    interval: form.partitionType === 'RANGE' ? form.interval.trim() : undefined,
    values: form.partitionType === 'LIST'
      ? form.values.split(',').map((value) => value.trim()).filter(Boolean)
      : undefined,
  } : null
  return sharding || partitioning ? { sharding, partitioning } : null
}

function placementLabel(placement?: PlacementRequest | null): string {
  const parts: string[] = []
  if (placement?.sharding) {
    const shard = placement.sharding
    parts.push(`分片：${shard.databaseCount}×${shard.tableCountPerDatabase}`)
  }
  if (placement?.partitioning) {
    const partition = placement.partitioning
    const detail = partition.type === 'HASH' && partition.count ? ` ${partition.count}`
      : partition.type === 'RANGE' && partition.interval ? ` ${partition.interval}`
        : partition.type === 'LIST' && partition.values?.length ? ` ${partition.values.join(',')}` : ''
    parts.push(`分区：${partition.type}${detail}`)
  }
  return parts.join(' / ') || '—'
}

export default function MaterializationsPage() {
  const [applicationInput, setApplicationInput] = useState('')
  const [application, setApplication] = useState('')
  const entities = useAsyncData(() => api.listEntities('', 50), [])
  const materializations = useAsyncData(() => api.listMaterializations(application), [application])
  const catalog = useAsyncData(() => api.exportCatalog(), [])
  const dialectOptions = catalog.data?.types.find((type) => type.type === 'DDL')?.dialects ?? ['POSTGRESQL']
  const [form, setForm] = useState(EMPTY_FORM)
  const [fieldOptions, setFieldOptions] = useState<FieldView[]>([])
  const [result, setResult] = useState<MapResponse | null>(null)
  const [placementSummary, setPlacementSummary] = useState('—')
  const [placementError, setPlacementError] = useState<string | null>(null)
  const placementRef = useRef<HTMLDetailsElement>(null)
  const [error, setError] = useState<unknown>(null)
  const [submitting, setSubmitting] = useState(false)

  const applyFilter = (event: FormEvent) => {
    event.preventDefault()
    setApplication(applicationInput.trim())
    materializations.reload()
  }

  const clearFilter = () => {
    setApplicationInput('')
    setApplication('')
    materializations.reload()
  }

  const update = <K extends keyof typeof EMPTY_FORM>(key: K, value: (typeof EMPTY_FORM)[K]) => {
    setPlacementError(null)
    setForm((current) => ({ ...current, [key]: value }))
  }

  const updateRow = (index: number, key: keyof MappingRow, value: string | boolean) => {
    setPlacementError(null)
    setForm((current) => ({
      ...current,
      mappings: current.mappings.map((row, i) => i === index ? { ...row, [key]: value } : row),
    }))
  }

  const loadFields = () => {
    setError(null)
    api.describe('ENTITY', form.entityCode.trim(), form.entityVersion.trim() || undefined)
      .then((detail) => setFieldOptions(detail.fields))
      .catch(setError)
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    const invalid = validatePlacement(form)
    if (invalid) {
      setPlacementError(invalid)
      placementRef.current?.setAttribute('open', '')
      return
    }
    setSubmitting(true)
    setError(null)
    setResult(null)
    const placement = buildPlacement(form)
    const payload: MapRequest = {
      entityCode: form.entityCode.trim(),
      entityVersion: form.entityVersion.trim(),
      applicationCode: form.applicationCode.trim(),
      targetKind: form.targetKind,
      targetName: form.targetName.trim(),
      dialectCode: form.dialect,
      fieldMappings: form.mappings.map((row): FieldMappingRequest => ({
        fieldCode: row.fieldCode,
        targetField: row.targetField,
        length: optionalNumber(row.length),
        precision: optionalNumber(row.precision),
        scale: optionalNumber(row.scale),
        masking: row.masking,
        nullable: row.nullable,
      })),
      placement,
    }
    setPlacementSummary(placementLabel(placement))
    api.materialize(payload)
      .then((response) => {
        setResult(response)
        materializations.reload()
      })
      .catch(setError)
      .finally(() => setSubmitting(false))
  }

  const artifactColumns: Column<MapResponse['artifacts'][number]>[] = [
    { header: '类型', cell: (item) => <Badge tone="blue">{item.kind}</Badge> },
    { header: '目标', cell: (item) => <span className="font-mono">{item.ref}</span> },
    { header: '内容哈希', cell: (item) => <span className="font-mono text-[11px] text-muted-foreground">{item.contentHash}</span> },
  ]

  const columns: Column<MaterializationEntry>[] = [
    { header: 'ID', cell: (row) => <span className="font-mono text-[10px] text-muted-foreground">{row.id}</span> },
    { header: '实体版本', cell: (row) => <span className="font-mono">{row.entityCode}@{row.entityVersion}</span> },
    { header: '应用', cell: (row) => <span className="font-mono">{row.applicationCode}</span> },
    { header: '载体类型', cell: (row) => <Badge tone="blue">{row.targetKind}</Badge> },
    { header: '目标名', cell: (row) => <span className="font-mono">{row.targetName}</span> },
    { header: 'Placement', cell: (row) => <span className="font-mono text-[10px] text-muted-foreground">{placementLabel(row.placement)}</span> },
  ]

  return (
    <>
      <PageHeader title="物化" description="L3 · 把已定稿的实体版本投影到表、接口或消息；载体只能由映射生成。" />

      <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_520px]">
        <Panel title="物化列表" subtitle="GET /api/v1/materializations?application=" actions={<Button onClick={materializations.reload}>刷新</Button>}>
          <form onSubmit={applyFilter} className="mb-3 flex flex-wrap items-end gap-2">
            <Field label="应用编码" className="min-w-48 flex-1">
              <TextInput value={applicationInput} onChange={(event) => setApplicationInput(event.target.value)} placeholder="留空显示全部" className="font-mono" />
            </Field>
            <Button type="submit" variant="primary">过滤</Button>
            <Button onClick={clearFilter}>全部</Button>
          </form>
          <AsyncView
            state={materializations}
            emptyTitle="暂无物化记录"
            emptyDescription="填写右侧映射并提交后，后端列表会自动刷新。"
            isEmpty={(data) => data.results.length === 0}
          >
            {(data) => <DataTable columns={columns} rows={data.results} rowKey={(row) => row.id} />}
          </AsyncView>
        </Panel>

        <Panel title="新建物化映射" subtitle="POST /api/v1/materializations">
          <form onSubmit={submit} className="space-y-3">
            <div className="grid grid-cols-2 gap-2">
              <Field label="实体编码 *">
                <TextInput required value={form.entityCode} onChange={(e) => update('entityCode', e.target.value)} placeholder="customer" className="font-mono" />
              </Field>
              <Field label="实体版本 *">
                <TextInput required value={form.entityVersion} onChange={(e) => update('entityVersion', e.target.value)} placeholder="1.0.0" className="font-mono" />
              </Field>
              <Field label="应用编码 *">
                <TextInput required value={form.applicationCode} onChange={(e) => update('applicationCode', e.target.value)} placeholder="crm" className="font-mono" />
              </Field>
              <Field label="目标类型 *">
                <SelectInput value={form.targetKind} onChange={(e) => update('targetKind', e.target.value)}>
                  {TARGET_KINDS.map((value) => <option key={value} value={value}>{value}</option>)}
                </SelectInput>
              </Field>
            </div>
            <Field label="目标名称 *">
              <TextInput required value={form.targetName} onChange={(e) => update('targetName', e.target.value)} placeholder="customer" className="font-mono" />
            </Field>

            <Field label="SQL 方言" hint="来自 /exports/catalog；TABLE 载体生成 DDL 时使用，缺省 POSTGRESQL">
              <SelectInput aria-label="SQL 方言" value={form.dialect} onChange={(e) => update('dialect', e.target.value)}>
                {dialectOptions.map((dialect) => <option key={dialect} value={dialect}>{dialect}</option>)}
              </SelectInput>
            </Field>

            <details ref={placementRef} className="rounded border border-border bg-muted/30 p-2" data-testid="placement-section">
              <summary className="cursor-pointer text-[11px] font-medium text-muted-foreground">
                分库分表 / 分区（可选）
              </summary>
              <div className="mt-2 space-y-2">
                <div className="flex flex-wrap gap-4">
                  <label className="flex items-center gap-2 text-[11px] text-muted-foreground">
                    <input type="checkbox" checked={form.shardingEnabled}
                      onChange={(e) => update('shardingEnabled', e.target.checked)} className="accent-primary" />
                    启用分库分表
                  </label>
                  <label className="flex items-center gap-2 text-[11px] text-muted-foreground">
                    <input type="checkbox" checked={form.partitioningEnabled}
                      onChange={(e) => update('partitioningEnabled', e.target.checked)} className="accent-primary" />
                    启用分区
                  </label>
                </div>
                {form.shardingEnabled && (
                  <div className="grid grid-cols-2 gap-1.5 rounded border border-border/70 p-2">
                    <Field label="库数">
                      <TextInput value={form.databaseCount} onChange={(e) => update('databaseCount', e.target.value)} inputMode="numeric" />
                    </Field>
                    <Field label="每库表数">
                      <TextInput value={form.tableCountPerDatabase} onChange={(e) => update('tableCountPerDatabase', e.target.value)} inputMode="numeric" />
                    </Field>
                    <Field label="分片键">
                      <TextInput value={form.shardKey} onChange={(e) => update('shardKey', e.target.value)} placeholder="实体字段 code，如 customer.id" className="font-mono" />
                    </Field>
                    <Field label="命名模式">
                      <TextInput value={form.namePattern} onChange={(e) => update('namePattern', e.target.value)} className="font-mono" />
                    </Field>
                  </div>
                )}
                {form.partitioningEnabled && (
                  <div className="grid grid-cols-2 gap-1.5 rounded border border-border/70 p-2">
                    <Field label="分区键">
                      <TextInput value={form.partitionKey} onChange={(e) => update('partitionKey', e.target.value)} placeholder="实体字段 code，如 customer.id" className="font-mono" />
                    </Field>
                    <Field label="分区类型">
                      <SelectInput aria-label="分区类型" value={form.partitionType}
                        onChange={(e) => update('partitionType', e.target.value as PartitionType)}>
                        {PARTITION_TYPES.map((value) => <option key={value} value={value}>{value}</option>)}
                      </SelectInput>
                    </Field>
                    {form.partitionType === 'HASH' && (
                      <Field label="分区数量">
                        <TextInput value={form.partitionCount} onChange={(e) => update('partitionCount', e.target.value)} inputMode="numeric" />
                      </Field>
                    )}
                    {form.partitionType === 'RANGE' && (
                      <Field label="区间 / 边界">
                        <TextInput value={form.interval} onChange={(e) => update('interval', e.target.value)} placeholder="1 MONTH 或 100" className="font-mono" />
                      </Field>
                    )}
                    {form.partitionType === 'LIST' && (
                      <Field label="LIST 值（逗号分隔）">
                        <TextInput value={form.values} onChange={(e) => update('values', e.target.value)} placeholder="A,B,C" className="font-mono" />
                      </Field>
                    )}
                  </div>
                )}
                {placementError && <p role="alert" className="text-[11px] text-destructive">{placementError}</p>}
              </div>
            </details>

            <div>
              <div className="mb-1 flex flex-wrap items-center justify-between gap-2">
                <span className="text-[11px] font-medium text-muted-foreground">字段映射</span>
                <div className="flex gap-2">
                  <Button onClick={loadFields}>载入实体字段</Button>
                  <Button onClick={() => update('mappings', [...form.mappings, { ...EMPTY_ROW }])}>+ 添加</Button>
                </div>
              </div>
              <AsyncView state={entities} emptyTitle="暂无实体可映射" isEmpty={(data) => data.results.length === 0}>
                {(data) => (
                  <p className="text-[10px] leading-4 text-muted-foreground/70">已有实体：{data.results.map((item) => item.code).join('、')}</p>
                )}
              </AsyncView>
              {form.mappings.length === 0 ? (
                <p className="text-[11px] text-muted-foreground/70">尚无映射行；后端会校验必填字段是否已映射。</p>
              ) : (
                <div className="space-y-2">
                  {form.mappings.map((row, index) => (
                    <div key={index} className="rounded border border-border bg-muted/40 p-2">
                      <div className="mb-1.5 flex items-center justify-between">
                        <span className="font-mono text-[10px] text-muted-foreground">mapping[{index}]</span>
                        <Button onClick={() => update('mappings', form.mappings.filter((_, i) => i !== index))}>删除</Button>
                      </div>
                      <div className="grid grid-cols-2 gap-1.5">
                        {fieldOptions.length ? (
                          <SelectInput value={row.fieldCode} onChange={(e) => updateRow(index, 'fieldCode', e.target.value)}>
                            <option value="">选择字段</option>
                            {fieldOptions.map((field) => <option key={field.code} value={field.code}>{field.code} · {field.name}</option>)}
                          </SelectInput>
                        ) : (
                          <TextInput value={row.fieldCode} onChange={(e) => updateRow(index, 'fieldCode', e.target.value)} placeholder="字段编码" className="font-mono" />
                        )}
                        <TextInput value={row.targetField} onChange={(e) => updateRow(index, 'targetField', e.target.value)} placeholder="目标字段" className="font-mono" />
                        <TextInput value={row.length} onChange={(e) => updateRow(index, 'length', e.target.value)} placeholder="长度" inputMode="numeric" />
                        <div className="grid grid-cols-2 gap-1.5">
                          <TextInput value={row.precision} onChange={(e) => updateRow(index, 'precision', e.target.value)} placeholder="精度" inputMode="numeric" />
                          <TextInput value={row.scale} onChange={(e) => updateRow(index, 'scale', e.target.value)} placeholder="小数位" inputMode="numeric" />
                        </div>
                        <SelectInput value={row.masking} onChange={(e) => updateRow(index, 'masking', e.target.value)}>
                          {MASKINGS.map((value) => <option key={value} value={value}>{value}</option>)}
                        </SelectInput>
                        <label className="flex items-center gap-1 text-[11px] text-muted-foreground">
                          <input type="checkbox" checked={row.nullable} onChange={(e) => updateRow(index, 'nullable', e.target.checked)} className="accent-primary" />
                          可空
                        </label>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>

            <Button type="submit" variant="primary" disabled={submitting} className="w-full">
              {submitting ? '提交中…' : '提交物化映射'}
            </Button>
          </form>

          {result && (
            <div className="mt-3 space-y-2">
              <div className="rounded border border-emerald-500/30 bg-emerald-500/10 px-2.5 py-2 text-xs text-emerald-700 dark:text-emerald-300">
                materializationId: <span className="font-mono">{result.materializationId}</span>
              </div>
              <div className="text-[11px] text-muted-foreground">
                Placement：<span className="font-mono" data-testid="placement-summary">{placementSummary}</span>
              </div>
              {result.artifacts.length ? (
                <DataTable columns={artifactColumns} rows={result.artifacts} rowKey={(item) => item.ref} />
              ) : (
                <Hint>后端未返回载体产物。</Hint>
              )}
            </div>
          )}
          {error !== null && <div className="mt-3"><ApiErrorView error={error} /></div>}
        </Panel>
      </div>
    </>
  )
}
