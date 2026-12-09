import { useState } from 'react'
import type { FormEvent } from 'react'
import { ApiError } from '../../api/client'
import { api } from '../../api/endpoints'
import type { QualityRuleRequest, QualityRuleResponse } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { AsyncView } from '../../components/AsyncView'
import { Badge, Button, Column, DataTable, Field, PageHeader, Panel, SelectInput, TextArea, TextInput } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'

const SCOPES = ['ENTITY', 'FIELD', 'TABLE', 'API']
const TYPES = ['NOT_NULL', 'ENUM', 'PATTERN', 'LENGTH', 'RANGE', 'MASK_COVERAGE']
const SEVERITIES = ['ERROR', 'WARN']

const EMPTY_FORM = {
  code: '',
  scope: 'ENTITY',
  target: '',
  type: 'LENGTH',
  severity: 'ERROR',
  params: '{}',
}

function parseParams(text: string): Record<string, unknown> {
  const parsed: unknown = JSON.parse(text.trim() || '{}')
  if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw new Error('params 必须是 JSON 对象')
  }
  return parsed as Record<string, unknown>
}

export default function QualityRulesPage() {
  const list = useAsyncData(() => api.listQualityRules(), [])
  const [form, setForm] = useState(EMPTY_FORM)
  const [error, setError] = useState<unknown>(null)
  const [submitting, setSubmitting] = useState(false)
  const [deleting, setDeleting] = useState<string | null>(null)

  const update = <K extends keyof typeof EMPTY_FORM>(key: K, value: string) =>
    setForm((current) => ({ ...current, [key]: value }))

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setError(null)
    let payload: QualityRuleRequest
    try {
      payload = {
        ...(form.code.trim() ? { code: form.code.trim() } : {}),
        scope: form.scope,
        target: form.target.trim(),
        type: form.type,
        severity: form.severity,
        params: parseParams(form.params),
      }
    } catch (cause) {
      setError(new ApiError({
        code: 'VALIDATION_FAILED',
        message: cause instanceof Error ? cause.message : 'params 不是合法 JSON',
      }))
      return
    }
    setSubmitting(true)
    api.createQualityRule(payload)
      .then(() => {
        setForm(EMPTY_FORM)
        list.reload()
      })
      .catch(setError)
      .finally(() => setSubmitting(false))
  }

  const remove = (rule: QualityRuleResponse) => {
    setError(null)
    setDeleting(rule.id)
    api.deleteQualityRule(rule.id)
      .then(() => list.reload())
      .catch(setError)
      .finally(() => setDeleting(null))
  }

  const columns: Column<QualityRuleResponse>[] = [
    { header: '编码', cell: (rule) => <span className="font-mono">{rule.code}</span> },
    { header: '范围', cell: (rule) => <Badge tone="blue">{rule.scope}</Badge> },
    { header: '目标', cell: (rule) => <span className="font-mono">{rule.target}</span> },
    { header: '类型', cell: (rule) => <Badge>{rule.type}</Badge> },
    { header: '级别', cell: (rule) => <Badge tone={rule.severity === 'ERROR' ? 'red' : 'amber'}>{rule.severity}</Badge> },
    { header: '表达式', cell: (rule) => <span className="font-mono text-[11px] text-muted-foreground">{rule.expression || '—'}</span> },
    {
      header: '操作',
      cell: (rule) => (
        <Button onClick={() => remove(rule)} disabled={deleting === rule.id}>
          {deleting === rule.id ? '删除中…' : '删除'}
        </Button>
      ),
    },
  ]

  return (
    <>
      <PageHeader title="质量规则" description="治理 · 规则由后端校验并执行；这里只负责录入、查看与删除。" />
      {error !== null && <div className="mb-4"><ApiErrorView error={error} /></div>}

      <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_380px]">
        <Panel title="规则列表" subtitle="GET /api/v1/quality-rules · DELETE /api/v1/quality-rules/{id}" actions={<Button onClick={list.reload}>刷新</Button>}>
          <AsyncView state={list} emptyTitle="还没有质量规则" emptyDescription="使用右侧表单创建第一条规则。">
            {(data) => <DataTable columns={columns} rows={data} rowKey={(rule) => rule.id} />}
          </AsyncView>
        </Panel>

        <Panel title="新建规则" subtitle="POST /api/v1/quality-rules">
          <form onSubmit={submit} className="space-y-3">
            <Field label="编码" hint="留空由后端生成">
              <TextInput value={form.code} onChange={(event) => update('code', event.target.value)} placeholder="rule.code" className="font-mono" />
            </Field>
            <Field label="目标编码 *">
              <TextInput required value={form.target} onChange={(event) => update('target', event.target.value)} placeholder="customer.mobile" className="font-mono" />
            </Field>
            <div className="grid grid-cols-2 gap-2">
              <Field label="范围 *">
                <SelectInput value={form.scope} onChange={(event) => update('scope', event.target.value)}>
                  {SCOPES.map((value) => <option key={value} value={value}>{value}</option>)}
                </SelectInput>
              </Field>
              <Field label="类型 *">
                <SelectInput value={form.type} onChange={(event) => update('type', event.target.value)}>
                  {TYPES.map((value) => <option key={value} value={value}>{value}</option>)}
                </SelectInput>
              </Field>
            </div>
            <Field label="级别 *">
              <SelectInput value={form.severity} onChange={(event) => update('severity', event.target.value)}>
                {SEVERITIES.map((value) => <option key={value} value={value}>{value}</option>)}
              </SelectInput>
            </Field>
            <Field label="参数 JSON" hint="按规则类型填写；合法 JSON 对象会原样提交给后端">
              <TextArea rows={6} value={form.params} onChange={(event) => update('params', event.target.value)} spellCheck={false} />
            </Field>
            <Button type="submit" variant="primary" disabled={submitting} className="w-full">
              {submitting ? '提交中…' : '创建规则'}
            </Button>
          </form>
        </Panel>
      </div>
    </>
  )
}
