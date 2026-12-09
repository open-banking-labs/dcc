import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../../api/endpoints'
import type { ApplyResponse, FieldRequest, ListEntry } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { AsyncView } from '../../components/AsyncView'
import { Badge, Button, Column, DataTable, Field, PageHeader, Panel, SelectInput, StatusBadge, TextArea, TextInput } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'

const DATA_TYPES = ['STRING', 'INTEGER', 'LONG', 'DECIMAL', 'BOOLEAN', 'DATE', 'DATETIME', 'ENUM', 'UUID', 'JSON']
const SENSITIVITIES = ['PUBLIC', 'INTERNAL', 'CONFIDENTIAL']

interface FieldRow {
  code: string
  name: string
  dictionaryCode: string
  inlineType: string
  required: boolean
  identity: boolean
  length: string
  precision: string
  scale: string
  sensitivity: string
}

const EMPTY_ROW: FieldRow = {
  code: '', name: '', dictionaryCode: '', inlineType: '', required: false, identity: false,
  length: '', precision: '', scale: '', sensitivity: 'INTERNAL',
}

const EMPTY_FORM = {
  code: '', conceptCode: '', name: '', description: '', extendsCode: '', version: '',
  fields: [] as FieldRow[],
}

function optionalNumber(value: string): number | null {
  if (!value.trim()) return null
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : null
}

export default function EntitiesPage() {
  const [query, setQuery] = useState('')
  const [submitted, setSubmitted] = useState('')
  const list = useAsyncData(() => api.listEntities(submitted, 50), [submitted])
  const [form, setForm] = useState(EMPTY_FORM)
  const [result, setResult] = useState<ApplyResponse | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [submitting, setSubmitting] = useState(false)

  const applyQuery = (event: FormEvent) => {
    event.preventDefault()
    setSubmitted(query.trim())
    list.reload()
  }

  const clearQuery = () => {
    setQuery('')
    setSubmitted('')
    list.reload()
  }

  const update = <K extends keyof typeof EMPTY_FORM>(key: K, value: (typeof EMPTY_FORM)[K]) =>
    setForm((current) => ({ ...current, [key]: value }))

  const updateRow = (index: number, key: keyof FieldRow, value: string | boolean) =>
    setForm((current) => ({
      ...current,
      fields: current.fields.map((row, i) => i === index ? { ...row, [key]: value } : row),
    }))

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    setResult(null)
    const fields: FieldRequest[] = form.fields.map((row) => ({
      code: row.code.trim(),
      name: row.name.trim(),
      dictionaryCode: row.dictionaryCode.trim() || undefined,
      inlineType: row.inlineType || undefined,
      required: row.required,
      identity: row.identity,
      length: optionalNumber(row.length),
      precision: optionalNumber(row.precision),
      scale: optionalNumber(row.scale),
      sensitivity: row.sensitivity,
    }))
    api.createEntity({
      code: form.code.trim(),
      conceptCode: form.conceptCode.trim(),
      name: form.name.trim() || undefined,
      description: form.description.trim() || undefined,
      extendsCode: form.extendsCode.trim() || undefined,
      version: form.version.trim() || undefined,
      fields,
    })
      .then((response) => {
        setResult(response)
        setForm(EMPTY_FORM)
        list.reload()
      })
      .catch(setError)
      .finally(() => setSubmitting(false))
  }

  const columns: Column<ListEntry>[] = [
    {
      header: '编码',
      cell: (entry) => (
        <Link className="font-mono text-xs text-primary hover:underline" to={`/entities/${encodeURIComponent(entry.code)}`}>
          {entry.code}
        </Link>
      ),
    },
    { header: '名称', cell: (entry) => entry.name },
    { header: '当前版本', cell: (entry) => <span className="font-mono text-xs">{entry.version ?? '—'}</span> },
    { header: '描述', cell: (entry) => <span className="text-xs text-muted-foreground">{entry.summary || '—'}</span> },
    { header: '状态', cell: (entry) => <StatusBadge value={entry.status} /> },
    { header: '物化数', cell: (entry) => <span className="font-mono text-xs">{entry.usageCount}</span> },
  ]

  return (
    <>
      <PageHeader title="实体" description="L2 · 逻辑实体与版本。字段可引用字典项，也可使用内联类型。" />

      <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_520px]">
        <Panel title="实体列表" subtitle="GET /api/v1/entities?query=&limit=" actions={<Button onClick={list.reload}>刷新</Button>}>
          <form onSubmit={applyQuery} className="mb-3 flex flex-wrap items-end gap-2">
            <Field label="查询（编码或名称）" className="min-w-48 flex-1">
              <TextInput value={query} onChange={(event) => setQuery(event.target.value)} placeholder="留空显示全部" />
            </Field>
            <Button type="submit" variant="primary">查询</Button>
            <Button onClick={clearQuery}>全部</Button>
          </form>
          <AsyncView state={list} emptyTitle="还没有实体" emptyDescription="使用右侧表单创建第一个实体。">
            {(data) => <DataTable columns={columns} rows={data.results} rowKey={(entry) => entry.code} />}
          </AsyncView>
        </Panel>

        <Panel title="新建实体" subtitle="POST /api/v1/entities">
          <form onSubmit={submit} className="space-y-3">
            <div className="grid grid-cols-2 gap-2">
              <Field label="实体编码 *"><TextInput required value={form.code} onChange={(e) => update('code', e.target.value)} placeholder="customer" className="font-mono" /></Field>
              <Field label="概念编码 *"><TextInput required value={form.conceptCode} onChange={(e) => update('conceptCode', e.target.value)} placeholder="customer" className="font-mono" /></Field>
              <Field label="名称"><TextInput value={form.name} onChange={(e) => update('name', e.target.value)} placeholder="客户" /></Field>
              <Field label="版本"><TextInput value={form.version} onChange={(e) => update('version', e.target.value)} placeholder="留空由后端决定" className="font-mono" /></Field>
            </div>
            <Field label="描述"><TextArea rows={2} value={form.description} onChange={(e) => update('description', e.target.value)} /></Field>
            <Field label="继承编码"><TextInput value={form.extendsCode} onChange={(e) => update('extendsCode', e.target.value)} placeholder="可选" className="font-mono" /></Field>

            <div>
              <div className="mb-1 flex items-center justify-between">
                <span className="text-[11px] font-medium text-muted-foreground">字段表</span>
                <Button onClick={() => update('fields', [...form.fields, { ...EMPTY_ROW }])}>+ 添加字段</Button>
              </div>
              {form.fields.length === 0 ? (
                <p className="text-[11px] text-muted-foreground/70">尚无字段；提交前由后端校验字段约束。</p>
              ) : (
                <div className="space-y-2">
                  {form.fields.map((row, index) => (
                    <div key={index} className="rounded border border-border bg-muted/40 p-2">
                      <div className="mb-1.5 flex items-center justify-between">
                        <span className="font-mono text-[10px] text-muted-foreground">field[{index}]</span>
                        <Button onClick={() => update('fields', form.fields.filter((_, i) => i !== index))}>删除</Button>
                      </div>
                      <div className="grid grid-cols-2 gap-1.5">
                        <TextInput value={row.code} onChange={(e) => updateRow(index, 'code', e.target.value)} placeholder="编码 *" className="font-mono" />
                        <TextInput value={row.name} onChange={(e) => updateRow(index, 'name', e.target.value)} placeholder="名称" />
                        <TextInput value={row.dictionaryCode} onChange={(e) => updateRow(index, 'dictionaryCode', e.target.value)} placeholder="字典编码" className="font-mono" />
                        <SelectInput value={row.inlineType} onChange={(e) => updateRow(index, 'inlineType', e.target.value)}>
                          <option value="">内联类型（可选）</option>
                          {DATA_TYPES.map((value) => <option key={value} value={value}>{value}</option>)}
                        </SelectInput>
                        <TextInput value={row.length} onChange={(e) => updateRow(index, 'length', e.target.value)} placeholder="长度" inputMode="numeric" />
                        <div className="grid grid-cols-2 gap-1.5">
                          <TextInput value={row.precision} onChange={(e) => updateRow(index, 'precision', e.target.value)} placeholder="精度" inputMode="numeric" />
                          <TextInput value={row.scale} onChange={(e) => updateRow(index, 'scale', e.target.value)} placeholder="小数位" inputMode="numeric" />
                        </div>
                        <SelectInput value={row.sensitivity} onChange={(e) => updateRow(index, 'sensitivity', e.target.value)}>
                          {SENSITIVITIES.map((value) => <option key={value} value={value}>{value}</option>)}
                        </SelectInput>
                        <div className="flex items-center gap-3 text-[11px] text-muted-foreground">
                          <label className="flex items-center gap-1"><input type="checkbox" checked={row.required} onChange={(e) => updateRow(index, 'required', e.target.checked)} className="accent-primary" />必填</label>
                          <label className="flex items-center gap-1"><input type="checkbox" checked={row.identity} onChange={(e) => updateRow(index, 'identity', e.target.checked)} className="accent-primary" />主键</label>
                        </div>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>

            <Button type="submit" variant="primary" disabled={submitting} className="w-full">
              {submitting ? '提交中…' : '创建实体'}
            </Button>
          </form>

          {result && (
            <div className="mt-3 rounded border border-emerald-500/30 bg-emerald-500/10 px-2.5 py-2 text-xs text-emerald-700 dark:text-emerald-300">
              <div className="flex flex-wrap items-center gap-2">
                已创建 <span className="font-mono font-semibold">{result.code}</span>
                <Badge tone="green">{result.status}</Badge>
                {result.version && <span className="font-mono">{result.version}</span>}
              </div>
              {result.changeKind && <div className="mt-1 font-mono text-[10px]">changeKind: {result.changeKind}</div>}
              {result.changeRequestId && <div className="mt-1 font-mono text-[10px]">changeRequestId: {result.changeRequestId}</div>}
            </div>
          )}
          {error !== null && <div className="mt-3"><ApiErrorView error={error} /></div>}
        </Panel>
      </div>
    </>
  )
}
