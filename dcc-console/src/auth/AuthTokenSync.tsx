import { useEffect, useLayoutEffect } from 'react'

import { setAccessToken, setRequestScope, setUnauthorizedHandler } from '@/lib/authToken'

import { useSession } from './session'

/**
 * 把会话同步进请求层：token 注入 apiClient，401 时触发重新登录。
 * 渲染为 null，挂在 SessionProvider 内即可全局生效。
 */
export function AuthTokenSync() {
  const session = useSession()

  useLayoutEffect(() => {
    setAccessToken(session.accessToken)
    setRequestScope(null, null)
  }, [session.accessToken, session.subject, session.tenant])

  useEffect(() => {
    setUnauthorizedHandler(() => session.signin())
    return () => setUnauthorizedHandler(null)
  }, [session])

  return null
}
