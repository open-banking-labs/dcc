import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'

import { applicationsApi, environmentsApi } from '@/api/tenancy'
import { useSession } from '@/auth/session'
import { ResourceContext, type ResourceContextValue } from '@/hooks/useResourceContext'
import { setRequestScope } from '@/lib/authToken'
import { PERMISSION } from '@/lib/permissions'
import {
  clearLegacyScopeKeys,
  clearScopedSelection,
  readScopedNumber,
  writeScopedString,
} from '@/lib/resourceScope'
import type { ApplicationView, EnvironmentView } from '@/types/tenant'

interface ResourceState {
  identityKey: string | null
  environments: EnvironmentView[]
  applications: ApplicationView[]
  environmentId: number | null
  applicationId: number | null
  loading: boolean
  error: string | null
}

const EMPTY_RESOURCES: Omit<ResourceState, 'identityKey' | 'loading' | 'error'> = {
  environments: [],
  applications: [],
  environmentId: null,
  applicationId: null,
}

/** 加载环境/应用清单并持有当前选择（持久化到 localStorage）。 */
export function ResourceProvider({ children }: { children: ReactNode }) {
  const { permissions, permissionsLoading, accessToken, tenant, subject } = useSession()
  const canReadTopology = permissions.includes(PERMISSION.topologyRead)
  const identityKey = accessToken && tenant && subject
    ? `${accessToken}\u0000${tenant}\u0000${subject}`
    : null
  const [state, setState] = useState<ResourceState>({
    identityKey: null,
    ...EMPTY_RESOURCES,
    loading: true,
    error: null,
  })
  const [revision, setRevision] = useState(0)

  const reload = useCallback(() => setRevision((current) => current + 1), [])

  useEffect(() => {
    clearLegacyScopeKeys(localStorage)
  }, [])

  useEffect(() => {
    if (permissionsLoading) return
    if (!identityKey || !tenant || !subject) {
      setRequestScope(null, null)
      setState({ identityKey, ...EMPTY_RESOURCES, loading: false, error: null })
      return
    }
    if (!canReadTopology) {
      // 没有租户拓扑权限（如平台管理员）时不得请求环境/应用，否则每次挂载都会得到 403。
      setRequestScope(null, null)
      setState({ identityKey, ...EMPTY_RESOURCES, loading: false, error: null })
      return
    }
    let cancelled = false
    setRequestScope(null, null)
    setState({ identityKey, ...EMPTY_RESOURCES, loading: true, error: null })
    Promise.all([environmentsApi.list(), applicationsApi.list()])
      .then(([envs, apps]) => {
        if (cancelled) return
        const storedEnvironmentId = readScopedNumber(
          localStorage, tenant, subject, 'environmentId',
        )
        const storedApplicationId = readScopedNumber(
          localStorage, tenant, subject, 'applicationId',
        )
        const selectedEnvironment = envs.find((env) => env.id === storedEnvironmentId) ?? envs[0]
        const selectedApplication = apps.find((app) => app.id === storedApplicationId) ?? apps[0]
        writeScopedString(localStorage, tenant, subject, 'environmentId',
          selectedEnvironment ? String(selectedEnvironment.id) : null)
        writeScopedString(localStorage, tenant, subject, 'applicationId',
          selectedApplication ? String(selectedApplication.id) : null)
        writeScopedString(localStorage, tenant, subject, 'environmentCode',
          selectedEnvironment?.code ?? null)
        writeScopedString(localStorage, tenant, subject, 'applicationCode',
          selectedApplication?.code ?? null)
        setRequestScope(selectedEnvironment?.code ?? null, selectedApplication?.code ?? null)
        setState({
          identityKey,
          environments: envs,
          applications: apps,
          environmentId: selectedEnvironment?.id ?? null,
          applicationId: selectedApplication?.id ?? null,
          loading: false,
          error: null,
        })
      })
      .catch((err: unknown) => {
        if (cancelled) return
        clearScopedSelection(localStorage, tenant, subject)
        setRequestScope(null, null)
        setState({
          identityKey,
          ...EMPTY_RESOURCES,
          loading: false,
          error: err instanceof Error ? err.message : '加载环境/应用失败',
        })
      })
    return () => {
      cancelled = true
    }
  }, [canReadTopology, identityKey, permissionsLoading, revision, subject, tenant])

  const setEnvironmentId = useCallback((id: number | null) => {
    if (state.identityKey !== identityKey || !tenant || !subject) return
    const selected = state.environments.find((environment) => environment.id === id)
    const selectedApplication = state.applications.find(
      (application) => application.id === state.applicationId,
    )
    writeScopedString(localStorage, tenant, subject, 'environmentId', id === null ? null : String(id))
    writeScopedString(localStorage, tenant, subject, 'environmentCode', selected?.code ?? null)
    setRequestScope(selected?.code ?? null, selectedApplication?.code ?? null)
    setState((previous) =>
      previous.identityKey === identityKey ? { ...previous, environmentId: id } : previous,
    )
  }, [identityKey, state, subject, tenant])

  const setApplicationId = useCallback((id: number | null) => {
    if (state.identityKey !== identityKey || !tenant || !subject) return
    const selected = state.applications.find((application) => application.id === id)
    const selectedEnvironment = state.environments.find(
      (environment) => environment.id === state.environmentId,
    )
    writeScopedString(localStorage, tenant, subject, 'applicationId', id === null ? null : String(id))
    writeScopedString(localStorage, tenant, subject, 'applicationCode', selected?.code ?? null)
    setRequestScope(selectedEnvironment?.code ?? null, selected?.code ?? null)
    setState((previous) =>
      previous.identityKey === identityKey ? { ...previous, applicationId: id } : previous,
    )
  }, [identityKey, state, subject, tenant])

  const visible = state.identityKey === identityKey
    ? state
    : { identityKey, ...EMPTY_RESOURCES, loading: true, error: null }

  const value = useMemo<ResourceContextValue>(
    () => ({
      environments: visible.environments,
      applications: visible.applications,
      environmentId: visible.environmentId,
      applicationId: visible.applicationId,
      loading: permissionsLoading || visible.loading,
      error: visible.error,
      reload,
      setEnvironmentId,
      setApplicationId,
    }),
    [visible, permissionsLoading, reload, setEnvironmentId, setApplicationId],
  )

  return <ResourceContext.Provider value={value}>{children}</ResourceContext.Provider>
}
