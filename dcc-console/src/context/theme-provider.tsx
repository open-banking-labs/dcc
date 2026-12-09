import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'

type Theme = 'light' | 'dark' | 'system'
type ResolvedTheme = 'light' | 'dark'
type Density = 'default' | 'compact'

const THEME_KEY = 'dcc.theme'
const DENSITY_KEY = 'dcc.density'

type ThemeProviderState = {
  theme: Theme
  resolvedTheme: ResolvedTheme
  setTheme: (theme: Theme) => void
  density: Density
  setDensity: (density: Density) => void
}

const ThemeContext = createContext<ThemeProviderState | null>(null)

function readTheme(): Theme {
  const value = localStorage.getItem(THEME_KEY)
  return value === 'light' || value === 'dark' || value === 'system' ? value : 'system'
}

function readDensity(): Density {
  return localStorage.getItem(DENSITY_KEY) === 'compact' ? 'compact' : 'default'
}

function systemTheme(): ResolvedTheme {
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

/** 主题与 GitHub 风格密度都持久化在 localStorage，刷新后保持一致。 */
export function ThemeProvider({ children }: { children: ReactNode }) {
  const [theme, setThemeState] = useState<Theme>(readTheme)
  const [density, setDensityState] = useState<Density>(readDensity)
  const resolvedTheme = useMemo(
    () => (theme === 'system' ? systemTheme() : theme),
    [theme],
  )

  useEffect(() => {
    const root = document.documentElement
    root.classList.remove('light', 'dark')
    root.classList.add(resolvedTheme)
    root.style.colorScheme = resolvedTheme
    document.querySelector("meta[name='theme-color']")
      ?.setAttribute('content', resolvedTheme === 'dark' ? '#0b0f19' : '#ffffff')
  }, [resolvedTheme])

  useEffect(() => {
    const media = window.matchMedia('(prefers-color-scheme: dark)')
    const onChange = () => {
      if (readTheme() === 'system') {
        document.documentElement.classList.remove('light', 'dark')
        document.documentElement.classList.add(systemTheme())
      }
    }
    media.addEventListener('change', onChange)
    return () => media.removeEventListener('change', onChange)
  }, [])

  useEffect(() => {
    document.documentElement.classList.toggle('density-compact', density === 'compact')
  }, [density])

  const setTheme = useCallback((value: Theme) => {
    localStorage.setItem(THEME_KEY, value)
    setThemeState(value)
  }, [])

  const setDensity = useCallback((value: Density) => {
    localStorage.setItem(DENSITY_KEY, value)
    setDensityState(value)
  }, [])

  const value = useMemo(
    () => ({ theme, resolvedTheme, setTheme, density, setDensity }),
    [theme, resolvedTheme, setTheme, density, setDensity],
  )

  return <ThemeContext value={value}>{children}</ThemeContext>
}

export function useTheme(): ThemeProviderState {
  const context = useContext(ThemeContext)
  if (!context) throw new Error('useTheme must be used within a ThemeProvider')
  return context
}
