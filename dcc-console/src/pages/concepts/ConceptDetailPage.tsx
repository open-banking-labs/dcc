import { Link, useParams } from 'react-router-dom'
import { api } from '../../api/endpoints'
import { AsyncView } from '../../components/AsyncView'
import { Badge, Button, KeyValue, PageHeader, Panel, StatusBadge } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'

export default function ConceptDetailPage() {
  const { code = '' } = useParams()
  const state = useAsyncData(() => api.describe('CONCEPT', code), [code])

  return (
    <>
      <PageHeader
        title="概念详情"
        description={`GET /api/v1/concepts/${code}`}
        actions={<Link to="/concepts"><Button>← 返回列表</Button></Link>}
      />
      <AsyncView state={state} emptyTitle="概念不存在">
        {(detail) => (
          <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_320px]">
            <Panel title={detail.name} subtitle={`${detail.kind} · ${detail.code}`}>
              <div className="grid gap-x-6 sm:grid-cols-2">
                <KeyValue label="编码"><span className="font-mono">{detail.code}</span></KeyValue>
                <KeyValue label="状态"><StatusBadge value={detail.status} /></KeyValue>
                <KeyValue label="定义">{detail.description || '—'}</KeyValue>
                <KeyValue label="别名">
                  {detail.aliases.length ? detail.aliases.map((alias) => <Badge key={alias} className="mr-1">{alias}</Badge>) : '—'}
                </KeyValue>
              </div>
            </Panel>
            <Panel title="响应原文" subtitle="DescribeResponse">
              <pre className="max-h-[480px] overflow-auto rounded border border-border bg-muted/40 p-2 font-mono text-[10px] leading-4 text-muted-foreground">
                {JSON.stringify(detail, null, 2)}
              </pre>
            </Panel>
          </div>
        )}
      </AsyncView>
    </>
  )
}
