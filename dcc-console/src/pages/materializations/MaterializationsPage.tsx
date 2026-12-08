import { useState } from 'react'
import type { FormEvent } from 'react'
import { api, listByKind } from '../../api/endpoints'
import { listMaterializations, rememberMaterialization } from '../../api/materializations'
import type { FieldView, FieldMappingRequest, MapRequest, MapResponse } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { AsyncView } from '../../components/AsyncView'
import { EmptyState } from '../../components/Loading'
import { Badge, Button, Column, DataTable, Field, Hint, PageHeader, Panel, SelectInput, TextInput } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'

const TARGET_KINDS = ['TABLE', 'API', 'MESSAGE']
const MASKINGS = ['NONE', 'PARTIAL', 'FULL', 'HASH']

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
  mappings: [] as MappingRow[],
}

function optionalNumber(value: string): number | null {
  if (!value.trim()) return null
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : null
}

export default function MaterializationsPage() {
  const entities = useAsyncData(() => listByKind('ENTITY'), [])
  const [form, setForm] = useState(EMPTY_FORM)
  const [fieldOptions, setFieldOptions] = useState<FieldView[]>([])
  const [result, setResult] = useState<MapResponse | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [submitting, setSubmitting] = useState(false)
  const [, setRevision] = useState(0)

  const update = <K extends keyof typeof EMPTY_FORM>(key: K, value: (typeof EMPTY_FORM)[K]) =>
    setForm((current) => ({ ...current, [key]: value }))

  const updateRow = (index: number, key: keyof MappingRow, value: string | boolean) =>
    setForm((current) => ({
      ...current,
      mappings: current.mappings.map((row, i) => i === index ? { ...row, [key]: value } : row),
    }))

  const loadFields = () => {
    setError(null)
    api.describe('ENTITY', form.entityCode.trim(), form.entityVersion.trim() || undefined)
      .then((detail) => setFieldOptions(detail.fields))
      .catch(setError)
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    setResult(null)
    const payload: MapRequest = {
      entityCode: form.entityCode.trim(),
      entityVersion: form.entityVersion.trim(),
      applicationCode: form.applicationCode.trim(),
      targetKind: form.targetKind,
      targetName: form.targetName.trim(),
      fieldMappings: form.mappings.map((row): FieldMappingRequest => ({
        fieldCode: row.fieldCode,
        targetField: row.targetField,
        length: optionalNumber(row.length),
        precision: optionalNumber(row.precision),
        scale: optionalNumber(row.scale),
        masking: row.masking,
        nullable: row.nullable,
      })),
    }
    api.materialize(payload)
      .then((response) => {
        rememberMaterialization(payload, response)
        setResult(response)
        setRevision((value) => value + 1)
      })
      .catch(setError)
      .finally(() => setSubmitting(false))
  }

  const artifactColumns: Column<MapResponse['artifacts'][number]>[] = [
    { header: '类型', cell: (item) => <Badge tone="blue">{item.kind}</Badge> },
    { header: '目标', cell: (item) => <span className="font-mono">{item.ref}</span> },
    { header: '内容哈希', cell: (item) => <span className="font-mono text-[11px] text-slate-500">{item.contentHash}</span> },
  ]

  const sessionColumns: Column<(ReturnType<typeof listMaterializations>)[number]>[] = [
    { header: '时间', cell: (row) => <span className="font-mono text-[11px]">{new Date(row.createdAt).toLocaleString('zh-CN')}</span> },
    { header: '实体版本', cell: (row) => <span className="font-mono">{row.request.entityCode}@{row.request.entityVersion}</span> },
    { header: '目标', cell: (row) => <span className="font-mono">{row.request.applicationCode}.{row.request.targetName}</span> },
    { header: '载体', cell: (row) => row.response.artifacts.map((item) => <Badge key={item.ref} tone="blue" className="mr-1">{item.kind} {item.ref}</Badge>) },
    { header: 'materializationId', cell: (row) => <span className="font-mono text-[10px] text-slate-500">{row.response.materializationId}</span> },
  ]

  return (
    <>
      <PageHeader title="物化" description="L3 · 把已定稿的实体版本投影到表、接口或消息；载体只能由映射生成。" />

      <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_520px]">
        <Panel title="本次会话的物化" subtitle="后端未提供列表接口，此处展示当前浏览器会话内创建的记录">
          {listMaterializations().length === 0 ? (
            <EmptyState title="本次会话还没有物化记录" description="填写右侧映射并提交后，结果会显示在这里。" />
          ) : (
            <DataTable columns={sessionColumns} rows={listMaterializations()} rowKey={(row) => row.response.materializationId} />
          )}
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

            <div>
              <div className="mb-1 flex flex-wrap items-center justify-between gap-2">
                <span className="text-[11px] font-medium text-slate-500">字段映射</span>
                <div className="flex gap-2">
                  <Button onClick={loadFields}>载入实体字段</Button>
                  <Button onClick={() => update('mappings', [...form.mappings, { ...EMPTY_ROW }])}>+ 添加</Button>
                </div>
              </div>
              <AsyncView state={entities} emptyTitle="暂无实体可映射" isEmpty={(data) => data.length === 0}>
                {(data) => (
                  <p className="text-[10px] leading-4 text-slate-400">已有实体：{data.map((item) => item.code).join('、')}</p>
                )}
              </AsyncView>
              {form.mappings.length === 0 ? (
                <p className="text-[11px] text-slate-400">尚无映射行；后端会校验必填字段是否已映射。</p>
              ) : (
                <div className="space-y-2">
                  {form.mappings.map((row, index) => (
                    <div key={index} className="rounded border border-slate-200 bg-slate-50 p-2">
                      <div className="mb-1.5 flex items-center justify-between">
                        <span className="font-mono text-[10px] text-slate-500">mapping[{index}]</span>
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
                        <label className="flex items-center gap-1 text-[11px] text-slate-600">
                          <input type="checkbox" checked={row.nullable} onChange={(e) => updateRow(index, 'nullable', e.target.checked)} className="accent-blue-600" />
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
              <div className="rounded border border-emerald-200 bg-emerald-50 px-2.5 py-2 text-xs text-emerald-800">
                materializationId: <span className="font-mono">{result.materializationId}</span>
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
