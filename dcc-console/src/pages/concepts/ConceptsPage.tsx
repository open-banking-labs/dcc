import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../../api/endpoints'
import type { ApplyResponse, ListEntry } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { AsyncView } from '../../components/AsyncView'
import { Badge, Button, Column, DataTable, Field, PageHeader, Panel, SelectInput, StatusBadge, TextArea, TextInput } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'

const EMPTY_FORM = {
  code: '',
  name: '',
  definition: '',
  aliases: '',
  domainCode: '',
  owner: '',
  sensitivity: 'INTERNAL',
}

const SENSITIVITIES = ['PUBLIC', 'INTERNAL', 'CONFIDENTIAL']

export default function ConceptsPage() {
  const [query, setQuery] = useState('')
  const [submitted, setSubmitted] = useState('')
  const list = useAsyncData(() => api.listConcepts(submitted, 50), [submitted])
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

  const update = (key: keyof typeof EMPTY_FORM, value: string) => setForm((current) => ({ ...current, [key]: value }))

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    setResult(null)
    api.createConcept({
      code: form.code.trim(),
      name: form.name.trim(),
      definition: form.definition.trim() || undefined,
      aliases: form.aliases.split(/[,，\s]+/).map((item) => item.trim()).filter(Boolean),
      domainCode: form.domainCode.trim() || undefined,
      owner: form.owner.trim() || undefined,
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

  const columns: Column<ListEntry>[] = [
    {
      header: '编码',
      cell: (entry) => (
        <Link className="font-mono text-xs text-primary hover:underline" to={`/concepts/${encodeURIComponent(entry.code)}`}>
          {entry.code}
        </Link>
      ),
    },
    { header: '名称', cell: (entry) => entry.name },
    { header: '定义', cell: (entry) => <span className="text-xs text-muted-foreground">{entry.summary || '—'}</span> },
    { header: '状态', cell: (entry) => <StatusBadge value={entry.status} /> },
    { header: '引用', cell: (entry) => <span className="font-mono text-xs">{entry.usageCount}</span> },
  ]

  return (
    <>
      <PageHeader title="概念" description="L1 · 业务语义的权威定义。列表直接读取后端列表接口。" />

      <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_360px]">
        <Panel
          title="概念列表"
          subtitle="GET /api/v1/concepts?query=&limit="
          actions={<Button onClick={list.reload}>刷新</Button>}
        >
          <form onSubmit={applyQuery} className="mb-3 flex flex-wrap items-end gap-2">
            <Field label="查询（编码或名称）" className="min-w-48 flex-1">
              <TextInput value={query} onChange={(event) => setQuery(event.target.value)} placeholder="留空显示全部" />
            </Field>
            <Button type="submit" variant="primary">查询</Button>
            <Button onClick={clearQuery}>全部</Button>
          </form>
          <AsyncView state={list} emptyTitle="还没有概念" emptyDescription="使用右侧表单创建第一个概念。">
            {(data) => <DataTable columns={columns} rows={data.results} rowKey={(entry) => entry.code} />}
          </AsyncView>
        </Panel>

        <Panel title="新建概念" subtitle="POST /api/v1/concepts">
          <form onSubmit={submit} className="space-y-3">
            <div className="grid grid-cols-2 gap-2">
              <Field label="编码 *"><TextInput required value={form.code} onChange={(e) => update('code', e.target.value)} placeholder="customer" className="font-mono" /></Field>
              <Field label="名称 *"><TextInput required value={form.name} onChange={(e) => update('name', e.target.value)} placeholder="客户" /></Field>
            </div>
            <Field label="定义"><TextArea rows={3} value={form.definition} onChange={(e) => update('definition', e.target.value)} placeholder="客户在平台中的统一语义" /></Field>
            <Field label="别名" hint="用逗号分隔"><TextInput value={form.aliases} onChange={(e) => update('aliases', e.target.value)} placeholder="客户, customer" /></Field>
            <div className="grid grid-cols-2 gap-2">
              <Field label="领域编码"><TextInput value={form.domainCode} onChange={(e) => update('domainCode', e.target.value)} placeholder="crm" /></Field>
              <Field label="负责人"><TextInput value={form.owner} onChange={(e) => update('owner', e.target.value)} placeholder="team" /></Field>
            </div>
            <Field label="敏感级别">
              <SelectInput value={form.sensitivity} onChange={(e) => update('sensitivity', e.target.value)}>
                {SENSITIVITIES.map((value) => <option key={value} value={value}>{value}</option>)}
              </SelectInput>
            </Field>
            <Button type="submit" variant="primary" disabled={submitting} className="w-full">
              {submitting ? '提交中…' : '创建概念'}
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
