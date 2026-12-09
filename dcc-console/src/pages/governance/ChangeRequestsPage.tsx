import { useState } from 'react'
import type { FormEvent } from 'react'
import { api } from '../../api/endpoints'
import type { ChangeRequestResponse } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { AsyncView } from '../../components/AsyncView'
import { Badge, Button, Column, DataTable, Field, PageHeader, Panel, SelectInput, StatusBadge, TextArea, TextInput } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'

const STATUSES = ['PENDING', 'APPROVED', 'REJECTED']

interface DecisionForm {
  id: string
  action: 'approve' | 'reject'
  actor: string
  note: string
}

export default function ChangeRequestsPage() {
  const [status, setStatus] = useState('PENDING')
  const [submitted, setSubmitted] = useState('PENDING')
  const list = useAsyncData(() => api.listChangeRequests(submitted), [submitted])
  const [decision, setDecision] = useState<DecisionForm | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [submitting, setSubmitting] = useState(false)

  const applyFilter = (event: FormEvent) => {
    event.preventDefault()
    setSubmitted(status)
    list.reload()
  }

  const startDecision = (request: ChangeRequestResponse, action: 'approve' | 'reject') => {
    setDecision({ id: request.id, action, actor: '', note: '' })
    setError(null)
  }

  const submitDecision = (event: FormEvent) => {
    event.preventDefault()
    if (!decision) return
    setSubmitting(true)
    setError(null)
    api.decideChangeRequest(decision.id, decision.action, {
      actor: decision.actor.trim(),
      note: decision.note.trim(),
    })
      .then(() => {
        setDecision(null)
        list.reload()
      })
      .catch(setError)
      .finally(() => setSubmitting(false))
  }

  const updateDecision = (key: 'actor' | 'note', value: string) =>
    setDecision((current) => current ? { ...current, [key]: value } : current)

  const columns: Column<ChangeRequestResponse>[] = [
    { header: 'ID', cell: (request) => <span className="font-mono text-[10px] text-slate-500">{request.id}</span> },
    { header: '目标', cell: (request) => <span className="font-mono">{request.target}</span> },
    { header: '目标类型', cell: (request) => <Badge tone="blue">{request.targetType}</Badge> },
    { header: '变更类型', cell: (request) => <Badge>{request.changeKind}</Badge> },
    { header: '状态', cell: (request) => <StatusBadge value={request.status} /> },
    { header: '差异摘要', cell: (request) => <span className="text-xs text-slate-600">{request.diffSummary || '—'}</span> },
    { header: '申请人', cell: (request) => <span className="font-mono text-[11px]">{request.requestedBy || '—'}</span> },
    { header: '决定人', cell: (request) => <span className="font-mono text-[11px]">{request.decidedBy || '—'}</span> },
    {
      header: '操作',
      cell: (request) => (
        <div className="flex gap-1.5">
          <Button onClick={() => startDecision(request, 'approve')}>批准</Button>
          <Button onClick={() => startDecision(request, 'reject')}>拒绝</Button>
        </div>
      ),
    },
  ]

  return (
    <>
      <PageHeader title="变更请求" description="治理 · 破坏性变更由后端判定，这里只展示请求并提交审批结论。" />
      {error !== null && <div className="mb-4"><ApiErrorView error={error} /></div>}

      <Panel title="变更请求列表" subtitle="GET /api/v1/change-requests?status=" className="mb-4" actions={<Button onClick={list.reload}>刷新</Button>}>
        <form onSubmit={applyFilter} className="mb-3 flex flex-wrap items-end gap-2">
          <Field label="状态过滤" className="w-48">
            <SelectInput value={status} onChange={(event) => setStatus(event.target.value)}>
              <option value="">全部（后端默认 PENDING）</option>
              {STATUSES.map((value) => <option key={value} value={value}>{value}</option>)}
            </SelectInput>
          </Field>
          <Button type="submit" variant="primary">应用过滤</Button>
        </form>
        <AsyncView state={list} emptyTitle="没有符合条件的变更请求" emptyDescription="切换状态过滤或点击刷新。">
          {(data) => <DataTable columns={columns} rows={data} rowKey={(request) => request.id} />}
        </AsyncView>
      </Panel>

      {decision && (
        <Panel title={`${decision.action === 'approve' ? '批准' : '拒绝'} · ${decision.id}`} subtitle={`POST /api/v1/change-requests/{id}/${decision.action}`}>
          <form onSubmit={submitDecision} className="grid items-start gap-3 sm:grid-cols-2">
            <Field label="操作人 actor *">
              <TextInput required value={decision.actor} onChange={(event) => updateDecision('actor', event.target.value)} placeholder="审批人" />
            </Field>
            <Field label="说明 note">
              <TextArea rows={2} value={decision.note} onChange={(event) => updateDecision('note', event.target.value)} placeholder="审批说明" />
            </Field>
            <div className="flex gap-2 sm:col-span-2">
              <Button type="submit" variant="primary" disabled={submitting}>
                {submitting ? '提交中…' : `确认${decision.action === 'approve' ? '批准' : '拒绝'}`}
              </Button>
              <Button onClick={() => setDecision(null)} disabled={submitting}>取消</Button>
            </div>
          </form>
        </Panel>
      )}
    </>
  )
}
