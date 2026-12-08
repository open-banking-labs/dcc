import { useState } from 'react'
import type { FormEvent } from 'react'
import { api } from '../../api/endpoints'
import type { ImpactResponse, Kind } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { EmptyState } from '../../components/Loading'
import { Badge, Button, Column, DataTable, Field, PageHeader, Panel, SelectInput, TextInput } from '../../components/ui'

const KINDS: Kind[] = ['CONCEPT', 'DICTIONARY', 'ENTITY']

export default function ImpactPage() {
  const [kind, setKind] = useState<Kind>('DICTIONARY')
  const [code, setCode] = useState('phone.mobile')
  const [change, setChange] = useState('DEPRECATE')
  const [result, setResult] = useState<ImpactResponse | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [loading, setLoading] = useState(false)

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setLoading(true)
    setError(null)
    setResult(null)
    api.impact(kind, code.trim(), change.trim() || 'DEPRECATE')
      .then(setResult)
      .catch(setError)
      .finally(() => setLoading(false))
  }

  const columns: Column<ImpactResponse['impacts'][number]>[] = [
    { header: '类型', cell: (item) => <Badge tone="blue">{item.kind}</Badge> },
    { header: '编码', cell: (item) => <span className="font-mono">{item.code}</span> },
    { header: '字段', cell: (item) => <span className="font-mono">{item.field || '—'}</span> },
    { header: '原因', cell: (item) => item.reason },
    {
      header: '级别',
      cell: (item) => <Badge tone={item.severity === 'BREAKING' ? 'red' : 'slate'}>{item.severity}</Badge>,
    },
  ]

  return (
    <>
      <PageHeader title="影响分析" description="变更或弃用前查看引用清单；级别与影响范围完全由后端计算。" />

      <Panel title="查询条件" subtitle="GET /api/v1/impact" className="mb-4">
        <form onSubmit={submit} className="flex flex-wrap items-end gap-3">
          <Field label="类型" className="w-44">
            <SelectInput value={kind} onChange={(event) => setKind(event.target.value as Kind)}>
              {KINDS.map((value) => <option key={value} value={value}>{value}</option>)}
            </SelectInput>
          </Field>
          <Field label="编码 *" className="min-w-56 flex-1">
            <TextInput required value={code} onChange={(event) => setCode(event.target.value)} placeholder="phone.mobile" className="font-mono" />
          </Field>
          <Field label="变更类型" className="w-44">
            <TextInput value={change} onChange={(event) => setChange(event.target.value)} placeholder="DEPRECATE" className="font-mono" />
          </Field>
          <Button type="submit" variant="primary" disabled={loading}>{loading ? '分析中…' : '分析影响'}</Button>
        </form>
      </Panel>

      <Panel title="引用清单" subtitle={result ? `total · ${result.total}` : '等待查询'}>
        {error ? (
          <ApiErrorView error={error} />
        ) : !result ? (
          <EmptyState title="还没有分析结果" description="填写 kind 与 code 后点击「分析影响」。" />
        ) : result.impacts.length === 0 ? (
          <EmptyState title="未发现引用" description="后端返回 total = 0，当前没有下游引用。" />
        ) : (
          <DataTable columns={columns} rows={result.impacts} rowKey={(item) => `${item.kind}:${item.code}:${item.field ?? ''}:${item.reason}`} />
        )}
      </Panel>
    </>
  )
}
