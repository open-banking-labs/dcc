import { ApiError, errorLabel } from '../api/client'
import { Button } from './ui'

export function ApiErrorView({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  const apiError = error instanceof ApiError
    ? error
    : new ApiError({ code: 'UNKNOWN', message: error instanceof Error ? error.message : String(error) })

  return (
    <div role="alert" className="rounded-md border border-destructive/30 bg-destructive/10 px-3 py-2.5">
      <div className="flex flex-wrap items-center gap-2">
        <span className="text-xs font-semibold text-red-700 dark:text-red-300">{errorLabel(apiError.code)}</span>
        <span className="rounded border border-destructive/30 bg-card px-1.5 py-0.5 font-mono text-[10px] text-red-700 dark:text-red-300">
          {apiError.code}
        </span>
        {apiError.status > 0 && (
          <span className="font-mono text-[10px] text-destructive">HTTP {apiError.status}</span>
        )}
      </div>
      <p className="mt-1.5 text-xs leading-5 text-red-700 dark:text-red-300">{apiError.message}</p>
      {apiError.details && Object.keys(apiError.details).length > 0 && (
        <pre className="mt-2 max-h-40 overflow-auto rounded border border-destructive/30 bg-card/70 p-2 font-mono text-[10px] leading-4 text-red-700 dark:text-red-300">
          {JSON.stringify(apiError.details, null, 2)}
        </pre>
      )}
      {apiError.traceId && (
        <p className="mt-2 font-mono text-[10px] text-destructive">traceId: {apiError.traceId}</p>
      )}
      {onRetry && (
        <Button className="mt-2" onClick={onRetry}>
          重试
        </Button>
      )}
    </div>
  )
}
