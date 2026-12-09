import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { api } from '../../api/endpoints'
import type { ExportCatalog, ExportCreateRequest } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { Badge, Button, Field, Panel, SelectInput, TextInput } from '../../components/ui'
import { FORMAT_LABELS, TYPE_LABELS, label } from './labels'

type ScopeMode = 'ALL' | 'APPLICATION' | 'CODES'

interface FormState {
  type: string
  format: string
  dialect: string
  scope: ScopeMode
  applicationCode: string
  codes: string
  templateCode: string
}

function emptyForm(): FormState {
  return { type: '', format: '', dialect: '', scope: 'ALL', applicationCode: '', codes: '', templateCode: '' }
}

export function ExportForm({ catalog, onCreated }: { catalog: ExportCatalog; onCreated: () => void }) {
  const [form, setForm] = useState<FormState>(emptyForm)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const [notice, setNotice] = useState('')

  const types = catalog.types
  const typeView = types.find((item) => item.type === form.type)
  const formats = typeView?.formats ?? []
  const dialects = typeView?.dialects ?? []

  useEffect(() => {
    const first = types[0]
    if (!first || form.type) return
    setForm((current) => ({
      ...current,
      type: first.type,
      format: first.formats[0] ?? '',
      dialect: first.dialects[0] ?? '',
      templateCode: first.templateCode,
    }))
  }, [types, form.type])

  const update = <K extends keyof FormState>(key: K, value: FormState[K]) =>
    setForm((current) => ({ ...current, [key]: value }))

  const chooseType = (type: string) => {
    const view = types.find((item) => item.type === type)
    setForm((current) => ({
      ...current,
      type,
      format: view?.formats[0] ?? '',
      dialect: view?.dialects[0] ?? '',
      templateCode: view?.templateCode ?? '',
    }))
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    const payload: ExportCreateRequest = { type: form.type, format: form.format }
    if (form.templateCode) payload.templateCode = form.templateCode
    if (form.dialect) payload.dialect = form.dialect
    if (form.scope === 'APPLICATION') payload.applicationCode = form.applicationCode.trim()
    if (form.scope === 'CODES') {
      payload.codes = form.codes.split(',').map((code) => code.trim()).filter(Boolean)
    }

    setSubmitting(true)
    setError(null)
    setNotice('')
    api.createExport(payload)
      .then((job) => {
        setForm(emptyForm())
        setNotice(`已创建 ${label(job.type, TYPE_LABELS)} 任务 ${job.exportId.slice(0, 8)}`)
        onCreated()
      })
      .catch(setError)
      .finally(() => setSubmitting(false))
  }

  const codes = form.codes.split(',').map((code) => code.trim()).filter(Boolean)
  const disabled = submitting || !form.format
    || (form.scope === 'APPLICATION' && !form.applicationCode)
    || (form.scope === 'CODES' && codes.length === 0)

  return (
    <Panel title="新建导出" subtitle="POST /api/v1/exports">
      <form onSubmit={submit} className="space-y-3">
        <Field label="导出类型 *">
          <SelectInput aria-label="导出类型" value={form.type} onChange={(event) => chooseType(event.target.value)}>
            {types.map((item) => (
              <option key={item.type} value={item.type}>{label(item.type, TYPE_LABELS)}</option>
            ))}
          </SelectInput>
        </Field>

        <Field label="格式 *">
          <SelectInput aria-label="格式" value={form.format} onChange={(event) => update('format', event.target.value)}>
            {formats.map((format) => (
              <option key={format} value={format}>{label(format, FORMAT_LABELS)}</option>
            ))}
          </SelectInput>
        </Field>

        {dialects.length > 0 && (
          <Field label="SQL 方言" hint="选项来自 /exports/catalog">
            <SelectInput aria-label="SQL 方言" value={form.dialect} onChange={(event) => update('dialect', event.target.value)}>
              {dialects.map((dialect) => (
                <option key={dialect} value={dialect}>{dialect}</option>
              ))}
            </SelectInput>
          </Field>
        )}

        <fieldset className="space-y-1.5">
          <legend className="text-xs font-medium text-muted-foreground">范围 *</legend>
          {([
            ['ALL', '整个租户'],
            ['APPLICATION', '按应用'],
            ['CODES', '按选中 code'],
          ] as const).map(([mode, title]) => (
            <label key={mode} className="flex items-center gap-2 text-xs text-foreground/90">
              <input
                type="radio"
                name="export-scope"
                checked={form.scope === mode}
                onChange={() => update('scope', mode)}
                className="accent-primary"
              />
              {title}
            </label>
          ))}
        </fieldset>

        {form.scope === 'APPLICATION' && (
          <Field label="应用">
            <SelectInput aria-label="应用" value={form.applicationCode} onChange={(event) => update('applicationCode', event.target.value)}>
              <option value="">选择应用</option>
              {catalog.applications.map((application) => (
                <option key={application.code} value={application.code}>
                  {application.code} · {application.materializations} 个物化
                </option>
              ))}
            </SelectInput>
          </Field>
        )}

        {form.scope === 'CODES' && (
          <Field
            label="选中 code"
            hint="按类型填写字典 code / 实体 code / 接口名，多个用逗号分隔"
          >
            <TextInput
              value={form.codes}
              onChange={(event) => update('codes', event.target.value)}
              placeholder="dictionary.code, entity.code"
              className="font-mono"
            />
          </Field>
        )}

        <Field label="模板" hint="由导出类型自动带入，只读">
          <TextInput readOnly value={form.templateCode} aria-label="模板" className="font-mono" />
        </Field>

        <div className="flex items-center gap-2">
          <Button type="submit" variant="primary" disabled={disabled}>创建</Button>
          {form.templateCode && <Badge tone="slate">{form.templateCode}</Badge>}
        </div>
        {notice && <p role="status" className="text-xs text-emerald-700 dark:text-emerald-300">{notice}</p>}
      </form>
      {error !== null && <div className="mt-3"><ApiErrorView error={error} /></div>}
    </Panel>
  )
}
