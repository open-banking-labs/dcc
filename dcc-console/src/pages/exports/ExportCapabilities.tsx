import type { ExportCatalog } from '../../api/types'
import { Badge } from '../../components/ui'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '../../components/ui/card'
import { FORMAT_LABELS, TYPE_LABELS, label } from './labels'

const CAPABILITIES = [
  { type: 'API_DOC', subtitle: '单接口 / 应用级 OpenAPI 文档', countKey: 'apis', countLabel: '接口' },
  { type: 'DICTIONARY', subtitle: '数据字典清单', countKey: 'dictionaries', countLabel: '字典' },
  { type: 'DDL', subtitle: '物化表结构', countKey: 'entities', countLabel: '实体' },
] as const

export function ExportCapabilities({ catalog }: { catalog: ExportCatalog }) {
  return (
    <section aria-label="导出能力" className="grid gap-3 md:grid-cols-3">
      {CAPABILITIES.map((capability) => {
        const type = catalog.types.find((item) => item.type === capability.type)
        const formats = type?.formats ?? []
        return (
          <Card key={capability.type} className="gap-0 py-0 shadow-sm">
            <CardHeader className="space-y-0 border-b bg-muted/30 px-3 py-2">
              <CardTitle className="text-sm">
                <h2>{TYPE_LABELS[capability.type] ?? capability.type}</h2>
              </CardTitle>
              <CardDescription className="text-[11px]">{capability.subtitle}</CardDescription>
            </CardHeader>
            <CardContent className="px-3 py-2.5">
              <div className="flex flex-wrap gap-1.5">
                {formats.length === 0 ? (
                  <span className="text-xs text-muted-foreground">—</span>
                ) : formats.map((format) => (
                  <Badge key={format} tone="blue">{label(format, FORMAT_LABELS)}</Badge>
                ))}
              </div>
              <p className="mt-3 text-xs text-muted-foreground">
                当前租户 {capability.countLabel}
                <span className="ml-2 font-mono font-semibold text-foreground">
                  {catalog.counts[capability.countKey]}
                </span>
              </p>
            </CardContent>
          </Card>
        )
      })}
    </section>
  )
}
