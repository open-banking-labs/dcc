import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../../api/endpoints'
import type { DdlScript } from '../../api/types'
import { AsyncView } from '../../components/AsyncView'
import { EmptyState } from '../../components/Loading'
import {
  Badge,
  Button,
  Column,
  DataTable,
  Field,
  PageHeader,
  Panel,
  SelectInput,
  TextInput,
} from '../../components/ui'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '../../components/ui/dialog'
import { useAsyncData } from '../../hooks/useAsyncData'
import {
  EMPTY_DDL_FILTERS,
  applicationOptions,
  filterDdlScripts,
  reviewBadge,
  scriptTransition,
} from './filters'
import type { DdlScriptFilters } from './filters'

function initialFilters(params: URLSearchParams): DdlScriptFilters {
  return {
    applicationCode: params.get('applicationCode') ?? '',
    targetRef: params.get('targetRef') ?? '',
    requiresReviewOnly: params.get('requiresReview') === 'true',
  }
}

export default function DdlScriptsPage() {
  const [searchParams] = useSearchParams()
  const [filters, setFilters] = useState<DdlScriptFilters>(() => initialFilters(searchParams))
  const scripts = useAsyncData(() => api.listDdlScripts(), [])
  // 目录只用于补全应用下拉；失败时不阻塞迁移历史本身。
  const catalog = useAsyncData(() => api.exportCatalog(), [])
  const [selected, setSelected] = useState<DdlScript | null>(null)
  const [notice, setNotice] = useState('')

  const applications = applicationOptions(
    catalog.data?.applications.map((application) => application.code) ?? [],
    scripts.data ?? [],
  )
  const applicationChoices = filters.applicationCode && !applications.includes(filters.applicationCode)
    ? [filters.applicationCode, ...applications]
    : applications

  const update = <K extends keyof DdlScriptFilters>(key: K, value: DdlScriptFilters[K]) =>
    setFilters((current) => ({ ...current, [key]: value }))

  const reset = () => setFilters(EMPTY_DDL_FILTERS)

  const openScript = (script: DdlScript) => {
    setNotice('')
    setSelected(script)
  }

  const copy = async () => {
    if (!selected) return
    try {
      await navigator.clipboard.writeText(selected.script)
      setNotice('已复制脚本内容')
    } catch {
      setNotice('复制失败：浏览器未授权剪贴板访问')
    }
  }

  const selectedBadge = selected ? reviewBadge(selected.requiresReview) : null

  const columns: Column<DdlScript>[] = [
    {
      header: '版本',
      cell: (script) => <span className="font-mono text-xs">{script.scriptVersion}</span>,
    },
    {
      header: '描述',
      cell: (script) => (
        <div>
          <div className="text-xs">{script.description}</div>
          <div className="mt-0.5 font-mono text-[10px] text-muted-foreground">
            {script.applicationCode} · {script.targetRef}
          </div>
        </div>
      ),
    },
    {
      header: '版本变更',
      cell: (script) => (
        <span className="whitespace-nowrap font-mono text-[11px]">{scriptTransition(script)}</span>
      ),
    },
    {
      header: '方言',
      cell: (script) => <Badge tone="blue">{script.dialectCode}</Badge>,
    },
    {
      header: '复核',
      cell: (script) => {
        const view = reviewBadge(script.requiresReview)
        return <Badge tone={view.tone}>{view.label}</Badge>
      },
    },
    {
      header: '创建时间',
      cell: (script) => (
        <span className="whitespace-nowrap font-mono text-[11px]">
          {new Date(script.createdAt).toLocaleString('zh-CN', { hour12: false })}
        </span>
      ),
    },
    {
      header: '操作',
      cell: (script) => <Button onClick={() => openScript(script)}>查看脚本</Button>,
    },
  ]

  return (
    <>
      <PageHeader
        title="迁移历史"
        description="L4 · 每个目标按 Flyway 风格追加 DDL 脚本；需人工复核的计划只包含步骤注释，不会直接执行。"
      />

      <Panel
        title="DDL 迁移历史"
        subtitle="GET /api/v1/ddl-scripts?applicationCode=&targetRef="
        actions={<Button onClick={scripts.reload}>刷新</Button>}
      >
        <div className="mb-3 flex flex-wrap items-end gap-2">
          <Field label="应用" className="w-48">
            <SelectInput
              aria-label="应用"
              value={filters.applicationCode}
              onChange={(event) => update('applicationCode', event.target.value)}
            >
              <option value="">全部应用</option>
              {applicationChoices.map((application) => (
                <option key={application} value={application}>{application}</option>
              ))}
            </SelectInput>
          </Field>
          <Field label="目标引用" className="w-64">
            <TextInput
              value={filters.targetRef}
              onChange={(event) => update('targetRef', event.target.value)}
              placeholder="支持部分匹配，如 crm.customer"
              className="font-mono"
            />
          </Field>
          <label className="flex h-8 items-center gap-2 text-xs text-foreground/90">
            <input
              type="checkbox"
              aria-label="只看需人工复核"
              checked={filters.requiresReviewOnly}
              onChange={(event) => update('requiresReviewOnly', event.target.checked)}
              className="accent-primary"
            />
            只看需人工复核
          </label>
          <Button onClick={reset}>重置</Button>
        </div>

        <AsyncView
          state={scripts}
          emptyTitle="还没有迁移脚本"
          emptyDescription="物化生成或导出 DDL 后，这里会记录每个目标的脚本版本与复核标记。"
        >
          {(all) => {
            const rows = filterDdlScripts(all, filters)
            if (rows.length === 0) {
              return (
                <EmptyState
                  title="没有匹配的迁移脚本"
                  description="调整应用、目标引用或「只看需人工复核」筛选后再试。"
                  action={{ label: '清除筛选', onClick: reset }}
                />
              )
            }
            return (
              <div className="space-y-2">
                <p aria-label="迁移脚本数量" className="text-[11px] text-muted-foreground">
                  共 <span className="font-mono text-foreground">{rows.length}</span> 条脚本
                  {' · '}需人工复核 <span className="font-mono text-amber-700 dark:text-amber-300">
                    {rows.filter((script) => script.requiresReview).length}
                  </span> 条
                </p>
                <DataTable columns={columns} rows={rows} rowKey={(script) => `${script.targetRef}-${script.scriptVersion}`} />
              </div>
            )
          }}
        </AsyncView>
      </Panel>

      <Dialog
        open={selected !== null}
        onOpenChange={(open) => {
          if (!open) {
            setSelected(null)
            setNotice('')
          }
        }}
      >
        <DialogContent className="sm:max-w-3xl">
          {selected && (
            <>
              <DialogHeader>
                <DialogTitle className="flex flex-wrap items-center gap-2">
                  <span className="font-mono">{selected.scriptVersion}</span>
                  <span className="text-sm font-normal text-muted-foreground">{selected.description}</span>
                </DialogTitle>
                <DialogDescription className="font-mono text-[11px]">
                  {selected.applicationCode} · {selected.targetRef} · {scriptTransition(selected)} · {selected.dialectCode}
                </DialogDescription>
              </DialogHeader>

              <div className="flex flex-wrap items-center gap-2">
                {selectedBadge && <Badge tone={selectedBadge.tone}>{selectedBadge.label}</Badge>}
                <span className="font-mono text-[10px] text-muted-foreground">
                  sha256: {selected.checksum}
                </span>
                <Button className="ml-auto" onClick={() => void copy()}>复制</Button>
              </div>
              {notice && <p role="status" className="text-xs text-emerald-700 dark:text-emerald-300">{notice}</p>}
              <pre
                aria-label="迁移脚本内容"
                className="max-h-[60vh] overflow-auto rounded border border-border bg-slate-900 p-3 font-mono text-[11px] leading-5 text-slate-100"
              >
                {selected.script}
              </pre>
            </>
          )}
        </DialogContent>
      </Dialog>
    </>
  )
}
