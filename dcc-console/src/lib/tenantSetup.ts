export type TenantSetupState = 'loading' | 'error' | 'needs-setup' | 'ready'

interface TopologyResources {
  loading: boolean
  error: string | null
  environments: readonly unknown[]
  applications: readonly unknown[]
}

/** 只有加载成功且两类资源都存在时，才算完成租户初始化。 */
export function tenantSetupState(resources: TopologyResources): TenantSetupState {
  if (resources.loading) return 'loading'
  if (resources.error) return 'error'
  if (resources.environments.length === 0 || resources.applications.length === 0) {
    return 'needs-setup'
  }
  return 'ready'
}

const TENANT_WORKSPACE_PATHS = [
  '/standards',
  '/tables',
  '/interfaces',
  '/templates',
  '/migrations',
  '/drift',
  '/generation',
]

/** 这些页面依赖「当前环境 × 当前应用」，初始化完成前不应挂载。 */
export function isTenantWorkspacePath(pathname: string): boolean {
  const normalized = pathname.length > 1 ? pathname.replace(/\/+$/, '') : pathname
  return TENANT_WORKSPACE_PATHS.some(
    (prefix) => normalized === prefix || normalized.startsWith(`${prefix}/`),
  )
}
