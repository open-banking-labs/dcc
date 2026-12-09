import { Link, useParams } from 'react-router-dom'
import { api } from '../../api/endpoints'
import { AsyncView } from '../../components/AsyncView'
import { EmptyState } from '../../components/Loading'
import { Badge, Button, DataTable, KeyValue, PageHeader, Panel, StatusBadge } from '../../components/ui'
import { useAsyncData } from '../../hooks/useAsyncData'
import type { Column } from '../../components/ui'
import type { EnumValue } from '../../api/types'

export default function DictionaryDetailPage() {
  const { code = '' } = useParams()
  const state = useAsyncData(() => api.describe('DICTIONARY', code), [code])

  const enumColumns: Column<EnumValue>[] = [
    { header: '编码', cell: (item) => <span className="font-mono">{item.code}</span> },
    { header: '标签', cell: (item) => item.label },
  ]

  return (
    <>
      <PageHeader
        title="字典详情"
        description={`GET /api/v1/dictionaries/${code}`}
        actions={<Link to="/dictionaries"><Button>← 返回列表</Button></Link>}
      />
      <AsyncView state={state} emptyTitle="字典项不存在" isEmpty={(detail) => detail.references.length === 0}>
        {(detail) => {
          const ref = detail.references[0]
          return (
            <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_360px]">
              <Panel title={detail.name} subtitle={`${detail.kind} · ${detail.code}`}>
                <div className="grid gap-x-6 sm:grid-cols-2">
                  <KeyValue label="编码"><span className="font-mono">{detail.code}</span></KeyValue>
                  <KeyValue label="状态"><StatusBadge value={detail.status} /></KeyValue>
                  <KeyValue label="数据类型"><Badge tone="blue">{ref.dataType}</Badge></KeyValue>
                  <KeyValue label="敏感级别"><Badge>{ref.sensitivity}</Badge></KeyValue>
                  <KeyValue label="长度"><span className="font-mono">{ref.length ?? '—'}</span></KeyValue>
                  <KeyValue label="精度 / 小数位"><span className="font-mono">{ref.precision ?? '—'} / {ref.scale ?? '—'}</span></KeyValue>
                  <KeyValue label="必填">{ref.required ? '是' : '否'}</KeyValue>
                  <KeyValue label="状态（字典约束）"><StatusBadge value={ref.status} /></KeyValue>
                  <KeyValue label="模式 / 正则"><span className="font-mono break-all">{ref.pattern || '—'}</span></KeyValue>
                </div>
              </Panel>
              <Panel title="枚举值" subtitle="DictionaryRef.enumValues">
                {ref.enumValues.length ? (
                  <DataTable columns={enumColumns} rows={ref.enumValues} rowKey={(item) => item.code} />
                ) : (
                  <EmptyState title="无枚举值" description="该字典项不是枚举类型或未配置枚举值。" />
                )}
              </Panel>
              <Panel title="响应原文" subtitle="DescribeResponse" className="xl:col-span-2">
                <pre className="max-h-[320px] overflow-auto rounded border border-border bg-muted/40 p-2 font-mono text-[10px] leading-4 text-muted-foreground">
                  {JSON.stringify(detail, null, 2)}
                </pre>
              </Panel>
            </div>
          )
        }}
      </AsyncView>
    </>
  )
}
