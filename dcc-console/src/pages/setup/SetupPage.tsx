import { CheckCircle2, CircleDashed } from 'lucide-react'

import { Link, Navigate } from 'react-router-dom'

import { useSession } from '@/auth/session'
import { ErrorState, LoadingState } from '@/components/feedback/StateViews'
import { PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/button'
import { useResourceContext } from '@/hooks/useResourceContext'
import { PERMISSION } from '@/lib/permissions'
import { tenantSetupState } from '@/lib/tenantSetup'

function ResourceStep({
  title,
  description,
  ready,
  count,
  to,
  canWrite,
}: {
  title: string
  description: string
  ready: boolean
  count: number
  to: string
  canWrite: boolean
}) {
  return (
    <li className="flex items-start gap-3 rounded-lg border border-border bg-card p-4">
      <span className={ready ? 'mt-0.5 text-status-success' : 'mt-0.5 text-muted-foreground'}>
        {ready
          ? <CheckCircle2 className="h-5 w-5" aria-hidden />
          : <CircleDashed className="h-5 w-5" aria-hidden />}
      </span>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-[14px] font-semibold text-foreground">{title}</h2>
          {ready ? (
            <span className="text-[12px] font-medium text-status-success">已就绪 · {count} 项</span>
          ) : canWrite ? (
            <Button asChild size="sm" variant="outline">
              <Link to={to}>去创建</Link>
            </Button>
          ) : (
            <span className="text-[12px] text-muted-foreground">请联系当前租户管理员创建</span>
          )}
        </div>
        <p className="mt-1.5 text-[13px] text-muted-foreground">{description}</p>
      </div>
    </li>
  )
}

/**
 * 新租户初始化：数标、表结构、接口、模板、迁移和生成都需要先有环境 × 应用。
 * 这里不重复创建表单，直接复用现有的环境/应用管理页。
 */
export function SetupPage() {
  const { permissions } = useSession()
  const { environments, applications, loading, error, reload } = useResourceContext()
  const canWrite = permissions.includes(PERMISSION.topologyWrite)
  const state = tenantSetupState({ loading, error, environments, applications })

  if (state === 'loading') {
    return <div className="p-6"><LoadingState text="正在检查租户资源…" /></div>
  }
  if (state === 'error') {
    return (
      <div className="p-6">
        <ErrorState message={error ?? '加载环境/应用失败'} onRetry={reload} />
      </div>
    )
  }
  if (state === 'ready') {
    return <Navigate to="/" replace />
  }

  return (
    <div className="space-y-5 p-6">
      <PageHeader
        title="初始化当前租户"
        description="环境与应用是维护数标、表结构、接口、模板、迁移和生成的必要前提"
      />

      <div className="rounded-lg border border-status-info/30 bg-status-info-soft px-4 py-3 text-[13px] text-foreground">
        当前租户还缺少{environments.length === 0 ? '环境' : ''}
        {environments.length === 0 && applications.length === 0 ? '和应用' : ''}
        {applications.length === 0 && environments.length > 0 ? '应用' : ''}。创建完成后页面会自动刷新，
        随后即可进入工作台。
      </div>

      <ol className="grid gap-3 lg:grid-cols-2">
        <ResourceStep
          title="1. 创建环境"
          description="例如 DEV、TEST、UAT、PROD。环境决定后续数据资产的部署与迁移范围。"
          ready={environments.length > 0}
          count={environments.length}
          to="/environments"
          canWrite={canWrite}
        />
        <ResourceStep
          title="2. 创建应用"
          description="例如公共基础、账务系统、客户系统。应用与当前环境共同确定维护范围。"
          ready={applications.length > 0}
          count={applications.length}
          to="/applications"
          canWrite={canWrite}
        />
      </ol>

      <div className="flex flex-wrap items-center gap-3">
        <Button size="sm" variant="outline" onClick={reload}>
          刷新状态
        </Button>
        <span className="text-[12px] text-muted-foreground">
          创建环境或应用后，顶部切换器和本页会自动更新。
        </span>
      </div>
    </div>
  )
}
