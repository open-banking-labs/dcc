import { useEffect, useState } from 'react'
import { api } from '../api/endpoints'
import type { ExportJob } from '../api/types'

const POLL_INTERVAL_MS = 2000
const ACTIVE_STATUSES = new Set(['PENDING', 'RUNNING'])

export interface ExportJobsState {
  data: ExportJob[]
  error: unknown
  loading: boolean
  reload: () => void
}

/**
 * Loads the job list once, then polls every 2s only while a job is pending/running.
 * The effect is keyed on the derived `active` flag, so the timer stops by itself
 * as soon as the newest snapshot contains no active jobs.
 */
export function useExportJobs(): ExportJobsState {
  const [data, setData] = useState<ExportJob[]>([])
  const [error, setError] = useState<unknown>(null)
  const [loading, setLoading] = useState(true)
  const [nonce, setNonce] = useState(0)
  const active = data.some((job) => ACTIVE_STATUSES.has(job.status))

  useEffect(() => {
    let cancelled = false
    const load = () => {
      api.listExports()
        .then((jobs) => {
          if (cancelled) return
          setData(jobs)
          setError(null)
        })
        .catch((cause: unknown) => {
          if (cancelled) return
          setError(cause)
        })
        .finally(() => {
          if (!cancelled) setLoading(false)
        })
    }

    load()
    if (!active) return () => { cancelled = true }

    const timer = window.setInterval(load, POLL_INTERVAL_MS)
    return () => {
      cancelled = true
      window.clearInterval(timer)
    }
  }, [active, nonce])

  return { data, error, loading, reload: () => setNonce((value) => value + 1) }
}
