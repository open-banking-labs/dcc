import { useState } from 'react'
import type { FormEvent } from 'react'
import { api } from '../../api/endpoints'
import type { GenerateRequest, GenerateResponse } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { EmptyState } from '../../components/Loading'
import { Badge, Button, Field, KeyValue, PageHeader, Panel, SelectInput, TextInput } from '../../components/ui'
import { Tabs, TabsList, TabsTrigger } from '../../components/ui/tabs'

const TARGET_KINDS = ['TABLE', 'API', 'MESSAGE']
const FORMATS = ['DDL', 'OPENAPI', 'DTO', 'VALIDATION']

const EMPTY_FORM: GenerateRequest = {
  entityCode: 'customer',
  entityVersion: '1.0.0',
  applicationCode: 'crm',
  targetKind: 'TABLE',
  targetName: 'customer',
  format: 'DDL',
}

export default function GeneratePage() {
  const [form, setForm] = useState(EMPTY_FORM)
  const [result, setResult] = useState<GenerateResponse | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [loading, setLoading] = useState(false)
  const [activeFile, setActiveFile] = useState(0)
  const [notice, setNotice] = useState('')

  const update = <K extends keyof GenerateRequest>(key: K, value: string) =>
    setForm((current) => ({ ...current, [key]: value }))

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setLoading(true)
    setError(null)
    setResult(null)
    setNotice('')
    api.generate(form)
      .then((response) => {
        setResult(response)
        setActiveFile(0)
      })
      .catch(setError)
      .finally(() => setLoading(false))
  }

  const copy = async () => {
    const file = result?.files[activeFile]
    if (!file) return
    try {
      await navigator.clipboard.writeText(file.content)
      setNotice(`已复制 ${file.name}`)
    } catch {
      setNotice('复制失败：浏览器未授权剪贴板访问')
    }
  }

  const download = () => {
    const file = result?.files[activeFile]
    if (!file) return
    const blob = new Blob([file.content], { type: file.mediaType || 'text/plain' })
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = file.name
    anchor.click()
    URL.revokeObjectURL(url)
    setNotice(`已下载 ${file.name}`)
  }

  const file = result?.files[activeFile]

  return (
    <>
      <PageHeader title="生成" description="L4 · 由实体版本与物化映射渲染载体；modelRef 是生成产物的权威标识。" />

      <div className="grid items-start gap-4 xl:grid-cols-[360px_minmax(0,1fr)]">
        <Panel title="生成条件" subtitle="POST /api/v1/generate">
          <form onSubmit={submit} className="space-y-3">
            <div className="grid grid-cols-2 gap-2">
              <Field label="实体编码 *"><TextInput required value={form.entityCode} onChange={(e) => update('entityCode', e.target.value)} className="font-mono" /></Field>
              <Field label="实体版本 *"><TextInput required value={form.entityVersion} onChange={(e) => update('entityVersion', e.target.value)} className="font-mono" /></Field>
              <Field label="应用编码 *"><TextInput required value={form.applicationCode} onChange={(e) => update('applicationCode', e.target.value)} className="font-mono" /></Field>
              <Field label="目标类型 *">
                <SelectInput value={form.targetKind} onChange={(e) => update('targetKind', e.target.value)}>
                  {TARGET_KINDS.map((value) => <option key={value} value={value}>{value}</option>)}
                </SelectInput>
              </Field>
            </div>
            <Field label="目标名称 *"><TextInput required value={form.targetName} onChange={(e) => update('targetName', e.target.value)} className="font-mono" /></Field>
            <Field label="格式 *">
              <SelectInput value={form.format} onChange={(e) => update('format', e.target.value)}>
                {FORMATS.map((value) => <option key={value} value={value}>{value}</option>)}
              </SelectInput>
            </Field>
            <Button type="submit" variant="primary" disabled={loading} className="w-full">
              {loading ? '生成中…' : '生成预览'}
            </Button>
          </form>
          {error !== null && <div className="mt-3"><ApiErrorView error={error} /></div>}
        </Panel>

        <Panel
          title="预览"
          subtitle={result ? `modelRef · ${result.modelRef}` : '等待生成'}
          actions={file ? (
            <>
              <Button onClick={copy}>复制</Button>
              <Button onClick={download}>下载</Button>
            </>
          ) : undefined}
        >
          {!result ? (
            <EmptyState title="还没有预览" description="填写左侧条件并点击「生成预览」，后端会返回文件列表与 modelRef。" />
          ) : (
            <div className="space-y-3">
              <div className="rounded border border-border bg-muted/40 px-2.5 py-2">
                <KeyValue label="modelRef"><span className="font-mono text-primary">{result.modelRef}</span></KeyValue>
                <KeyValue label="文件数"><span className="font-mono">{result.files.length}</span></KeyValue>
                {notice && <KeyValue label="操作"><span className="text-emerald-700 dark:text-emerald-300">{notice}</span></KeyValue>}
              </div>

              {result.files.length === 0 ? (
                <EmptyState title="未生成文件" description="后端返回了空的 files 列表。" />
              ) : (
                <>
                  <Tabs
                    value={String(activeFile)}
                    onValueChange={(value) => { setActiveFile(Number(value)); setNotice('') }}
                  >
                    <TabsList className="flex h-auto w-full flex-wrap justify-start gap-1 bg-muted/40 p-1">
                      {result.files.map((item, index) => (
                        <TabsTrigger key={`${item.name}-${index}`} value={String(index)} className="font-mono text-xs">
                          {item.name}
                        </TabsTrigger>
                      ))}
                    </TabsList>
                  </Tabs>
                  {file && (
                    <div>
                      <div className="mb-1.5 flex flex-wrap items-center gap-2 text-[11px] text-muted-foreground">
                        <Badge tone="blue">{file.mediaType}</Badge>
                        <span className="font-mono">sha256: {file.sha256}</span>
                      </div>
                      <pre className="max-h-[620px] overflow-auto rounded border border-border bg-slate-900 p-3 font-mono text-[11px] leading-5 text-slate-100">
                        {file.content}
                      </pre>
                    </div>
                  )}
                </>
              )}
            </div>
          )}
        </Panel>
      </div>
    </>
  )
}
