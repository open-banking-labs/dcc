import { useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { api } from '../../api/endpoints'
import type { DictionaryRef, FieldView } from '../../api/types'
import { AsyncView } from '../../components/AsyncView'
import { Badge, Button, KeyValue, PageHeader, Panel, StatusBadge } from '../../components/ui'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../../components/ui/table'
import { useAsyncData } from '../../hooks/useAsyncData'

export default function EntityDetailPage() {
  const { code = '' } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const activeVersion = searchParams.get('version') ?? ''
  const [expanded, setExpanded] = useState<string | null>(null)

  const versions = useAsyncData(() => api.listEntityVersions(code), [code])
  const state = useAsyncData(
    () => api.describe('ENTITY', code, activeVersion || undefined),
    [code, activeVersion],
  )

  return (
    <>
      <PageHeader
        title="实体详情"
        description={`GET /api/v1/entities/${code} · 字段内联展示所引用字典项的类型与约束`}
        actions={<Link to="/entities"><Button>← 返回列表</Button></Link>}
      />

      <Panel title="版本" subtitle={`GET /api/v1/entities/${code}/versions`} className="mb-4">
        <div className="mb-2">
          <Button
            variant={activeVersion ? 'secondary' : 'primary'}
            onClick={() => { setExpanded(null); setSearchParams({}) }}
          >
            当前版本
          </Button>
        </div>
        <AsyncView
          state={versions}
          emptyTitle="暂无历史版本"
          isEmpty={(data) => data.results.length === 0}
        >
          {(data) => (
            <div className="flex flex-wrap gap-1.5">
              {data.results.map((version) => (
                <Button
                  key={version.version}
                  variant={activeVersion === version.version ? 'primary' : 'secondary'}
                  onClick={() => { setExpanded(null); setSearchParams({ version: version.version }) }}
                >
                  <span className="font-mono">{version.version}</span>
                  <span className="text-[10px] opacity-70">{version.name}</span>
                  <Badge>{version.status}</Badge>
                </Button>
              ))}
            </div>
          )}
        </AsyncView>
      </Panel>

      <AsyncView state={state} emptyTitle="实体不存在">
        {(detail) => (
          <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_280px]">
            <div className="space-y-4">
              <Panel title={`${detail.name} · ${detail.version ?? '—'}`} subtitle={`${detail.kind} · ${detail.code}`}>
                <div className="grid gap-x-6 sm:grid-cols-2">
                  <KeyValue label="编码"><span className="font-mono">{detail.code}</span></KeyValue>
                  <KeyValue label="版本"><span className="font-mono">{detail.version ?? '—'}</span></KeyValue>
                  <KeyValue label="状态"><StatusBadge value={detail.status} /></KeyValue>
                  <KeyValue label="字段数"><span className="font-mono">{detail.fields.length}</span></KeyValue>
                  <KeyValue label="描述">{detail.description || '—'}</KeyValue>
                </div>
              </Panel>

              <Panel title="字段表" subtitle="点击「约束」展开字典项定义">
                {detail.fields.length === 0 ? (
                  <p className="py-4 text-xs text-muted-foreground">该版本没有字段。</p>
                ) : (
                  <div className="overflow-hidden rounded-md border border-border">
                    <Table className="text-xs [&_th]:h-9 [&_th]:bg-muted/50 [&_th]:text-[11px] [&_th]:uppercase [&_th]:tracking-wide [&_th]:text-muted-foreground">
                      <TableHeader>
                        <TableRow>
                          {['编码', '名称', '字典编码', '类型', '必填', '主键', '长度', '精度', '敏感级别', '约束'].map((header) => (
                            <TableHead key={header} className="px-2.5">{header}</TableHead>
                          ))}
                        </TableRow>
                      </TableHeader>
                      <TableBody>
                        {detail.fields.map((field) => (
                          <FieldRows
                            key={field.code}
                            field={field}
                            expanded={expanded === field.code}
                            onToggle={() => setExpanded((current) => current === field.code ? null : field.code)}
                          />
                        ))}
                      </TableBody>
                    </Table>
                  </div>
                )}
              </Panel>
            </div>

            <Panel title="引用字典" subtitle="DescribeResponse.references">
              {detail.references.length === 0 ? (
                <p className="py-3 text-xs text-muted-foreground">未引用字典项。</p>
              ) : (
                <div className="space-y-2">
                  {detail.references.map((ref) => (
                    <div key={ref.code} className="rounded border border-border bg-muted/40 p-2">
                      <div className="font-mono text-xs text-primary">{ref.code}</div>
                      <div className="mt-1 flex flex-wrap gap-1">
                        <Badge tone="blue">{ref.dataType}</Badge>
                        <Badge>{ref.required ? '必填' : '可选'}</Badge>
                        <Badge>{ref.sensitivity}</Badge>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </Panel>
          </div>
        )}
      </AsyncView>
    </>
  )
}

function FieldRows({
  field,
  expanded,
  onToggle,
}: {
  field: FieldView
  expanded: boolean
  onToggle: () => void
}) {
  return (
    <>
      <TableRow className="align-top hover:bg-muted/40">
        <TableCell className="whitespace-nowrap px-2.5 py-2 font-mono text-xs">{field.code}</TableCell>
        <TableCell className="whitespace-nowrap px-2.5 py-2">{field.name}</TableCell>
        <TableCell className="whitespace-nowrap px-2.5 py-2 font-mono text-[11px] text-primary">{field.dictionaryCode ?? '—'}</TableCell>
        <TableCell className="whitespace-nowrap px-2.5 py-2 font-mono text-[11px]">{field.dataType}</TableCell>
        <TableCell className="px-2.5 py-2">{field.required ? '是' : '否'}</TableCell>
        <TableCell className="px-2.5 py-2">{field.identity ? '是' : '否'}</TableCell>
        <TableCell className="px-2.5 py-2 font-mono">{field.length ?? '—'}</TableCell>
        <TableCell className="px-2.5 py-2 font-mono">{field.precision ?? '—'}{field.scale !== null ? `,${field.scale}` : ''}</TableCell>
        <TableCell className="whitespace-nowrap px-2.5 py-2"><Badge>{field.sensitivity}</Badge></TableCell>
        <TableCell className="px-2.5 py-2"><Button onClick={onToggle}>{expanded ? '收起' : '约束'}</Button></TableCell>
      </TableRow>
      {expanded && (
        <TableRow className="border-t bg-muted/40">
          <TableCell colSpan={10} className="px-3 py-3">
            <ConstraintDetail field={field} />
          </TableCell>
        </TableRow>
      )}
    </>
  )
}

function ConstraintDetail({ field }: { field: FieldView }) {
  const ref: DictionaryRef | null = field.dictionary
  if (!ref) {
    return (
      <div className="text-xs text-muted-foreground">
        <p>字段为内联类型：{field.dataType}。无字典约束可展开。</p>
        {field.derivedExpression && <p className="mt-1 font-mono text-[11px]">派生表达式：{field.derivedExpression}</p>}
      </div>
    )
  }
  return (
    <div className="grid gap-x-6 sm:grid-cols-2">
      <KeyValue label="字典编码"><span className="font-mono">{ref.code}</span></KeyValue>
      <KeyValue label="数据类型 / 状态"><Badge tone="blue">{ref.dataType}</Badge> <StatusBadge value={ref.status} /></KeyValue>
      <KeyValue label="长度"><span className="font-mono">{ref.length ?? '—'}</span></KeyValue>
      <KeyValue label="精度 / 小数位"><span className="font-mono">{ref.precision ?? '—'} / {ref.scale ?? '—'}</span></KeyValue>
      <KeyValue label="必填 / 敏感级别">{ref.required ? '必填' : '可选'} · <Badge>{ref.sensitivity}</Badge></KeyValue>
      <KeyValue label="模式"><span className="font-mono break-all">{ref.pattern || '—'}</span></KeyValue>
      <KeyValue label="枚举值">
        {ref.enumValues.length
          ? ref.enumValues.map((item) => <Badge key={item.code} className="mr-1">{item.code} · {item.label}</Badge>)
          : '—'}
      </KeyValue>
      {field.derivedExpression && <KeyValue label="派生表达式"><span className="font-mono">{field.derivedExpression}</span></KeyValue>}
    </div>
  )
}
