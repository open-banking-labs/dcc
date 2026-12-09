import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../../api/endpoints'
import type { Kind, SearchHit } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { AsyncView } from '../../components/AsyncView'
import { Loading } from '../../components/Loading'
import { Badge, Button, Column, DataTable, Field, PageHeader, Panel, SelectInput, StatusBadge, TextInput } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'

const KINDS: Kind[] = ['CONCEPT', 'DICTIONARY', 'ENTITY']

const DETAIL_PATH: Record<Kind, string> = {
  CONCEPT: '/concepts',
  DICTIONARY: '/dictionaries',
  ENTITY: '/entities',
}

export default function SearchPage() {
  const [query, setQuery] = useState('手机号')
  const [submitted, setSubmitted] = useState('手机号')
  const [kinds, setKinds] = useState<Kind[]>([])
  const [limit, setLimit] = useState(20)
  const kindsKey = kinds.join(',')

  const state = useAsyncData(() => api.search(submitted, kinds, limit), [submitted, kindsKey, limit])

  const toggle = (kind: Kind) => {
    setKinds((current) => current.includes(kind) ? current.filter((item) => item !== kind) : [...current, kind])
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setSubmitted(query.trim())
  }

  const columns: Column<SearchHit>[] = [
    {
      header: '类型',
      cell: (hit) => <Badge tone={hit.kind === 'DICTIONARY' ? 'blue' : 'slate'}>{hit.kind}</Badge>,
    },
    {
      header: '编码',
      cell: (hit) => (
        <Link className="font-mono text-xs text-primary hover:underline" to={`${DETAIL_PATH[hit.kind]}/${encodeURIComponent(hit.code)}`}>
          {hit.code}
        </Link>
      ),
    },
    { header: '名称', cell: (hit) => <span className="text-xs text-foreground">{hit.name}</span> },
    { header: '摘要', cell: (hit) => <span className="text-xs text-muted-foreground">{hit.summary || '—'}</span> },
    { header: '状态', cell: (hit) => <StatusBadge value={hit.status} /> },
    { header: '引用数', cell: (hit) => <span className="font-mono text-xs text-foreground/90">{hit.usageCount}</span> },
    { header: '相关度', cell: (hit) => <span className="font-mono text-xs text-muted-foreground">{hit.score.toFixed(2)}</span> },
  ]

  return (
    <>
      <PageHeader
        title="搜索"
        description="新建前先查重。引用数来自后端真实引用投影，是判断复用还是新建的依据。"
      />

      <Panel title="复用检查" subtitle="GET /api/v1/search" className="mb-4">
        <form onSubmit={submit} className="flex flex-wrap items-end gap-3">
          <Field label="关键词" className="min-w-64 flex-1">
            <TextInput
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder="例如：手机号 / customer"
              autoFocus
            />
          </Field>
          <Field label="类型过滤" className="min-w-64">
            <div className="flex flex-wrap gap-1.5">
              {KINDS.map((kind) => (
                <Button
                  key={kind}
                  variant={kinds.includes(kind) ? 'primary' : 'secondary'}
                  onClick={() => toggle(kind)}
                  aria-pressed={kinds.includes(kind)}
                >
                  {kind}
                </Button>
              ))}
            </div>
          </Field>
          <Field label="数量">
            <SelectInput value={limit} onChange={(event) => setLimit(Number(event.target.value))} className="w-24">
              {[10, 20, 50, 100].map((value) => <option key={value} value={value}>{value}</option>)}
            </SelectInput>
          </Field>
          <Button type="submit" variant="primary">搜索</Button>
        </form>
      </Panel>

      <Panel title={`结果${state.data ? ` · ${state.data.results.length}` : ''}`} subtitle={`query=${submitted || '（空）'}`}>
        {submitted === '' ? (
          <p className="py-4 text-xs text-amber-700 dark:text-amber-300">请输入关键词后搜索。</p>
        ) : state.loading ? (
          <Loading />
        ) : state.error ? (
          <ApiErrorView error={state.error} onRetry={state.reload} />
        ) : (
          <AsyncView state={state} emptyTitle="没有匹配的定义" emptyDescription="换个关键词，或清空类型过滤再试。">
            {(data) => <DataTable columns={columns} rows={data.results} rowKey={(hit) => `${hit.kind}:${hit.code}`} />}
          </AsyncView>
        )}
      </Panel>
    </>
  )
}
