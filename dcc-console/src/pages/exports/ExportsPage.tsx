import { api } from '../../api/endpoints'
import { AsyncView } from '../../components/AsyncView'
import { PageHeader } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'
import { useExportJobs } from '../../hooks/useExportJobs'
import { ExportCapabilities } from './ExportCapabilities'
import { ExportForm } from './ExportForm'
import { ExportJobsPanel } from './ExportJobsPanel'

export default function ExportsPage() {
  const catalog = useAsyncData(() => api.exportCatalog(), [])
  const jobs = useExportJobs()

  return (
    <>
      <PageHeader
        title="导出"
        description="产物面 · 从当前租户元数据生成接口文档、数据字典与表结构文件。"
      />
      <AsyncView state={catalog} isEmpty={() => false}>
        {(data) => (
          <div className="space-y-4">
            <p aria-label="租户数量" className="text-xs text-muted-foreground">
              当前租户：字典 <span className="font-mono text-foreground">{data.counts.dictionaries}</span>
              {' · '}实体 <span className="font-mono text-foreground">{data.counts.entities}</span>
              {' · '}接口 <span className="font-mono text-foreground">{data.counts.apis}</span>
            </p>
            <ExportCapabilities catalog={data} />
            <div className="grid items-start gap-4 xl:grid-cols-[380px_minmax(0,1fr)]">
              <ExportForm catalog={data} onCreated={jobs.reload} />
              <ExportJobsPanel state={jobs} />
            </div>
          </div>
        )}
      </AsyncView>
    </>
  )
}
