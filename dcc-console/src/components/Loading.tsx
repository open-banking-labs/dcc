import { Button } from './ui'
import { Skeleton } from './ui/skeleton'

export function Loading({ label = '加载中…' }: { label?: string }) {
  return (
    <div role="status" className="flex items-center gap-2 px-1 py-6 text-xs text-muted-foreground">
      <Skeleton className="size-3.5 animate-spin rounded-full border-2 border-muted-foreground/30 border-t-primary" />
      {label}
    </div>
  )
}

export function EmptyState({
  title = '暂无数据',
  description,
  action,
}: {
  title?: string
  description?: string
  action?: { label: string; onClick: () => void }
}) {
  return (
    <div className="flex flex-col items-center justify-center gap-2 rounded-md border border-dashed border-border bg-muted/30 px-4 py-10 text-center">
      <div className="font-mono text-2xl text-muted-foreground/50">∅</div>
      <p className="text-xs font-medium text-foreground">{title}</p>
      {description && <p className="max-w-md text-[11px] leading-5 text-muted-foreground">{description}</p>}
      {action && (
        <Button variant="primary" onClick={action.onClick}>
          {action.label}
        </Button>
      )}
    </div>
  )
}
