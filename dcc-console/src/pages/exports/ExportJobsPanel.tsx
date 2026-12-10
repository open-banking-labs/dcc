import { useState } from 'react'
import type { MouseEvent } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../../api/endpoints'
import type { ExportJob } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { AsyncView } from '../../components/AsyncView'
import { Badge, Button, Column, DataTable, Panel } from '../../components/ui'
import type { ExportJobsState } from '../../hooks/useExportJobs'
import { FORMAT_LABELS, STATUS_TONES, TYPE_LABELS, label, scopeSummary } from './labels'

type DownloadHandler = (event: MouseEvent<HTMLAnchorElement>, job: ExportJob) => void

function makeColumns(onDownload: DownloadHandler): Column<ExportJob>[] {
  return [
    { header: '类型', cell: (job) => label(job.type, TYPE_LABELS) },
    { header: '格式', cell: (job) => <Badge tone="slate">{label(job.format, FORMAT_LABELS)}</Badge> },
    { header: '范围摘要', cell: (job) => <span className="text-[11px] text-muted-foreground">{scopeSummary(job)}</span> },
    {
      header: '迁移历史',
      cell: (job) => job.type === 'DDL' ? (
        <Link
          to={`/ddl-scripts${job.applicationCode ? `?applicationCode=${encodeURIComponent(job.applicationCode)}` : ''}`}
          className="whitespace-nowrap text-xs text-primary hover:underline"
        >
          查看迁移历史
        </Link>
      ) : <span className="text-xs text-muted-foreground">—</span>,
    },
    { header: '状态', cell: (job) => <Badge tone={STATUS_TONES[job.status] ?? 'slate'}>{job.status}</Badge> },
    {
      header: '创建时间',
      cell: (job) => (
        <span className="font-mono text-[11px]">
          {new Date(job.createdAt).toLocaleString('zh-CN', { hour12: false })}
        </span>
      ),
    },
    {
      header: '文件',
      cell: (job) => job.status === 'SUCCEEDED' && job.fileName ? (
        <a
          href={`/api/v1/exports/${encodeURIComponent(job.exportId)}/file`}
          aria-label="下载"
          title={job.fileName}
          className="text-xs text-primary hover:underline"
          onClick={(event) => onDownload(event, job)}
        >
          下载
        </a>
      ) : <span className="text-xs text-muted-foreground">—</span>,
    },
    {
      header: '失败原因',
      cell: (job) => job.error ? (
        <span className="text-[11px] text-red-700 dark:text-red-300">{job.error}</span>
      ) : <span className="text-xs text-muted-foreground">—</span>,
    },
  ]
}

async function download(job: ExportJob): Promise<void> {
  const blob = await api.downloadExport(job.exportId)
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = job.fileName ?? `export-${job.exportId}`
  anchor.click()
  URL.revokeObjectURL(url)
}

export function ExportJobsPanel({ state }: { state: ExportJobsState }) {
  const [error, setError] = useState<unknown>(null)

  const onDownload = (event: MouseEvent<HTMLAnchorElement>, job: ExportJob) => {
    event.preventDefault()
    setError(null)
    void download(job).catch(setError)
  }

  return (
    <Panel
      title="导出任务"
      subtitle="GET /api/v1/exports · PENDING/RUNNING 时每 2 秒刷新"
      actions={<Button onClick={state.reload}>刷新</Button>}
    >
      <AsyncView
        state={state}
        emptyTitle="还没有导出任务"
        emptyDescription="使用左侧表单创建第一个导出任务。"
      >
        {(jobs) => <DataTable columns={makeColumns(onDownload)} rows={jobs} rowKey={(job) => job.exportId} />}
      </AsyncView>
      {error !== null && <div className="mt-3"><ApiErrorView error={error} /></div>}
    </Panel>
  )
}
