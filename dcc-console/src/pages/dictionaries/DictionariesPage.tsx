import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, listByKind } from '../../api/endpoints'
import type { ApplyResponse, SearchHit } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { AsyncView } from '../../components/AsyncView'
import { Hint, Badge, Button, Column, DataTable, Field, PageHeader, Panel, SelectInput, StatusBadge, TextInput } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'

const DATA_TYPES = ['STRING', 'INTEGER', 'LONG', 'DECIMAL', 'BOOLEAN', 'DATE', 'DATETIME', 'ENUM', 'UUID', 'JSON']
const SENSITIVITIES = ['PUBLIC', 'INTERNAL', 'CONFIDENTIAL']

interface EnumRow {
  code: string
  label: string
}

const EMPTY_FORM = {
  code: '',
  name: '',
  dataType: 'STRING',
  length: '',
  precision: '',
  scale: '',
  required: false,
  pattern: '',
  sensitivity: 'INTERNAL',
  enumValues: [] as EnumRow[],
}

function optionalNumber(value: string): number | null {
  if (!value.trim()) return null
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : null
}

export default function DictionariesPage() {
  const list = useAsyncData(() => listByKind('DICTIONARY'), [])
  const [form, setForm] = useState(EMPTY_FORM)
  const [result, setResult] = useState<ApplyResponse | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [submitting, setSubmitting] = useState(false)

  const update = <K extends keyof typeof EMPTY_FORM>(key: K, value: (typeof EMPTY_FORM)[K]) =>
    setForm((current) => ({ ...current, [key]: value }))

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    setResult(null)
    api.createDictionary({
      code: form.code.trim(),
      name: form.name.trim(),
      dataType: form.dataType,
      length: optionalNumber(form.length),
      precision: optionalNumber(form.precision),
      scale: optionalNumber(form.scale),
      required: form.required,
      pattern: form.pattern.trim() || undefined,
      enumValues: form.enumValues.filter((item) => item.code && item.label),
      sensitivity: form.sensitivity,
    })
      .then((response) => {
        setResult(response)
        setForm(EMPTY_FORM)
        list.reload()
      })
      .catch(setError)
      .finally(() => setSubmitting(false))
  }

  const columns: Column<SearchHit>[] = [
    {
      header: '编码',
      cell: (hit) => (
        <Link className="font-mono text-xs text-blue-600 hover:underline" to={`/dictionaries/${encodeURIComponent(hit.code)}`}>
          {hit.code}
        </Link>
      ),
    },
    { header: '名称', cell: (hit) => hit.name },
    { header: '摘要', cell: (hit) => <span className="font-mono text-[11px] text-slate-500">{hit.summary}</span> },
    { header: '状态', cell: (hit) => <StatusBadge value={hit.status} /> },
    { header: '引用', cell: (hit) => <span className="font-mono text-xs">{hit.usageCount}</span> },
  ]

  return (
    <>
      <PageHeader title="字典" description="L1 · 字段类型、长度、精度、必填与敏感级别的可复用定义。" />

      <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_400px]">
        <Panel title="字典列表" subtitle="POST /api/v1/dictionaries 创建后自动刷新" actions={<Button onClick={list.reload}>刷新</Button>}>
          <Hint>后端暂无字典列表接口，此处按单字符检索汇总全部字典项。</Hint>
          <AsyncView state={list} emptyTitle="还没有字典项" emptyDescription="使用右侧表单创建第一个字典项。">
            {(data) => <DataTable columns={columns} rows={data} rowKey={(hit) => hit.code} />}
          </AsyncView>
        </Panel>

        <Panel title="新建字典项" subtitle="POST /api/v1/dictionaries">
          <form onSubmit={submit} className="space-y-3">
            <div className="grid grid-cols-2 gap-2">
              <Field label="编码 *"><TextInput required value={form.code} onChange={(e) => update('code', e.target.value)} placeholder="phone.mobile" className="font-mono" /></Field>
              <Field label="名称 *"><TextInput required value={form.name} onChange={(e) => update('name', e.target.value)} placeholder="手机号" /></Field>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <Field label="数据类型 *">
                <SelectInput value={form.dataType} onChange={(e) => update('dataType', e.target.value)}>
                  {DATA_TYPES.map((value) => <option key={value} value={value}>{value}</option>)}
                </SelectInput>
              </Field>
              <Field label="敏感级别">
                <SelectInput value={form.sensitivity} onChange={(e) => update('sensitivity', e.target.value)}>
                  {SENSITIVITIES.map((value) => <option key={value} value={value}>{value}</option>)}
                </SelectInput>
              </Field>
            </div>
            <div className="grid grid-cols-3 gap-2">
              <Field label="长度"><TextInput inputMode="numeric" value={form.length} onChange={(e) => update('length', e.target.value)} placeholder="—" /></Field>
              <Field label="精度"><TextInput inputMode="numeric" value={form.precision} onChange={(e) => update('precision', e.target.value)} placeholder="—" /></Field>
              <Field label="小数位"><TextInput inputMode="numeric" value={form.scale} onChange={(e) => update('scale', e.target.value)} placeholder="—" /></Field>
            </div>
            <Field label="模式 / 正则"><TextInput value={form.pattern} onChange={(e) => update('pattern', e.target.value)} placeholder="^1[3-9]\\d{9}$" className="font-mono" /></Field>
            <label className="flex items-center gap-2 text-xs text-slate-700">
              <input type="checkbox" checked={form.required} onChange={(e) => update('required', e.target.checked)} className="accent-blue-600" />
              必填
            </label>

            <div>
              <div className="mb-1 flex items-center justify-between">
                <span className="text-[11px] font-medium text-slate-500">枚举值</span>
                <Button onClick={() => update('enumValues', [...form.enumValues, { code: '', label: '' }])}>+ 添加</Button>
              </div>
              {form.enumValues.length === 0 ? (
                <p className="text-[11px] text-slate-400">非枚举类型可留空</p>
              ) : (
                <div className="space-y-1.5">
                  {form.enumValues.map((row, index) => (
                    <div key={index} className="flex gap-1.5">
                      <TextInput
                        value={row.code}
                        onChange={(e) => update('enumValues', form.enumValues.map((item, i) => i === index ? { ...item, code: e.target.value } : item))}
                        placeholder="code"
                        className="font-mono"
                      />
                      <TextInput
                        value={row.label}
                        onChange={(e) => update('enumValues', form.enumValues.map((item, i) => i === index ? { ...item, label: e.target.value } : item))}
                        placeholder="标签"
                      />
                      <Button onClick={() => update('enumValues', form.enumValues.filter((_, i) => i !== index))}>×</Button>
                    </div>
                  ))}
                </div>
              )}
            </div>

            <Button type="submit" variant="primary" disabled={submitting} className="w-full">
              {submitting ? '提交中…' : '创建字典项'}
            </Button>
          </form>

          {result && (
            <div className="mt-3 rounded border border-emerald-200 bg-emerald-50 px-2.5 py-2 text-xs text-emerald-800">
              已创建 <span className="font-mono font-semibold">{result.code}</span>
              <Badge tone="green" className="ml-2">{result.status}</Badge>
            </div>
          )}
          {error !== null && <div className="mt-3"><ApiErrorView error={error} /></div>}
        </Panel>
      </div>
    </>
  )
}
