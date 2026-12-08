import type { ReactNode } from 'react'
import type { AsyncState } from '../hooks/useAsyncData'
import { ApiErrorView } from './ApiError'
import { EmptyState, Loading } from './Loading'

export function AsyncView<T>({
  state,
  children,
  emptyTitle,
  emptyDescription,
  isEmpty = (data) => Array.isArray(data) && data.length === 0,
}: {
  state: AsyncState<T>
  children: (data: T) => ReactNode
  emptyTitle?: string
  emptyDescription?: string
  isEmpty?: (data: T) => boolean
}) {
  if (state.loading) return <div className="rounded-md border border-slate-200 bg-white p-3"><Loading /></div>
  if (state.error) return <ApiErrorView error={state.error} onRetry={state.reload} />
  if (state.data === null) return null
  if (isEmpty(state.data)) {
    return <EmptyState title={emptyTitle} description={emptyDescription} action={{ label: '重新加载', onClick: state.reload }} />
  }
  return <>{children(state.data)}</>
}
