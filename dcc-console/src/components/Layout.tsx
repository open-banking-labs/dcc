import { useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { Link, NavLink, useLocation } from 'react-router-dom'
import { Button, Field, TextInput } from './ui'

const NAV_GROUPS = [
  {
    title: '元数据',
    items: [
      { to: '/search', label: '搜索', icon: '⌕' },
      { to: '/concepts', label: '概念', icon: '◇' },
      { to: '/dictionaries', label: '字典', icon: '≡' },
      { to: '/entities', label: '实体', icon: '▣' },
      { to: '/materializations', label: '物化', icon: '⇥' },
      { to: '/generate', label: '生成', icon: '⌘' },
      { to: '/impact', label: '影响分析', icon: '◎' },
    ],
  },
  {
    title: '治理',
    items: [
      { to: '/quality-rules', label: '质量规则', icon: '✓' },
      { to: '/change-requests', label: '变更请求', icon: '⚖' },
    ],
  },
  {
    title: '平台',
    items: [{ to: '/admin', label: '运营台', icon: '⚙' }],
  },
]

const ROUTE_LABELS: Record<string, string> = {
  search: '搜索',
  concepts: '概念',
  dictionaries: '字典',
  entities: '实体',
  materializations: '物化',
  generate: '生成',
  impact: '影响分析',
  'quality-rules': '质量规则',
  'change-requests': '变更请求',
  admin: '运营台',
}

export function Layout({ children }: { children: ReactNode }) {
  const location = useLocation()
  const segments = location.pathname.split('/').filter(Boolean)
  const current = segments[0] ?? 'search'
  const [tokenOpen, setTokenOpen] = useState(false)
  const [tokenDraft, setTokenDraft] = useState('')

  const openToken = () => {
    setTokenDraft(localStorage.getItem('dcc.token') ?? '')
    setTokenOpen(true)
  }

  const saveToken = (event: FormEvent) => {
    event.preventDefault()
    const token = tokenDraft.trim()
    if (token) localStorage.setItem('dcc.token', token)
    else localStorage.removeItem('dcc.token')
    setTokenOpen(false)
    window.location.reload()
  }

  const clearToken = () => {
    localStorage.removeItem('dcc.token')
    setTokenOpen(false)
    window.location.reload()
  }

  return (
    <div className="min-h-screen">
      <aside className="fixed inset-y-0 left-0 z-20 flex w-56 flex-col border-r border-slate-800 bg-slate-900 text-slate-300">
        <Link to="/" className="flex items-center gap-2.5 border-b border-slate-800 px-4 py-4">
          <span className="flex h-7 w-7 items-center justify-center rounded bg-blue-600 font-mono text-xs font-bold text-white">
            D
          </span>
          <span>
            <span className="block text-[13px] font-semibold text-white">DCC 控制台</span>
            <span className="block font-mono text-[10px] text-slate-500">v2 · metadata platform</span>
          </span>
        </Link>

        <nav className="flex-1 overflow-y-auto px-2 py-3">
          {NAV_GROUPS.map((group) => (
            <div key={group.title} className="mb-4">
              <div className="px-2 pb-1 text-[10px] font-semibold uppercase tracking-widest text-slate-500">
                {group.title}
              </div>
              <div className="space-y-0.5">
                {group.items.map((item) => (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    className={({ isActive }) =>
                      `flex items-center gap-2 rounded px-2 py-1.5 text-xs transition ${
                        isActive
                          ? 'bg-slate-800 font-medium text-white'
                          : 'text-slate-400 hover:bg-slate-800/60 hover:text-slate-100'
                      }`
                    }
                  >
                    <span className="w-4 text-center font-mono text-sm text-slate-500">{item.icon}</span>
                    {item.label}
                  </NavLink>
                ))}
              </div>
            </div>
          ))}
        </nav>

        <div className="border-t border-slate-800 px-4 py-3 font-mono text-[10px] leading-5 text-slate-500">
          <div>API /api/v1 · /api/admin</div>
          <div>REST · MCP 同源</div>
        </div>
      </aside>

      <div className="ml-56 min-h-screen">
        <header className="sticky top-0 z-10 flex items-center justify-between gap-4 border-b border-slate-200 bg-white/95 px-6 py-2 backdrop-blur">
          <nav aria-label="面包屑" className="flex items-center gap-1.5 font-mono text-[11px] text-slate-500">
            <Link to="/" className="hover:text-blue-600">
              控制台
            </Link>
            <span className="text-slate-300">/</span>
            <span className={segments.length > 1 ? '' : 'text-slate-800'}>
              {ROUTE_LABELS[current] ?? current}
            </span>
            {segments.slice(1).map((segment, index) => (
              <span key={`${segment}-${index}`} className="flex items-center gap-1.5">
                <span className="text-slate-300">/</span>
                <span className="text-slate-800">{decodeURIComponent(segment)}</span>
              </span>
            ))}
          </nav>
          <Button onClick={openToken} title="设置 Bearer token（保存在 localStorage）">
            Token
          </Button>
        </header>
        <main className="mx-auto max-w-[1600px] px-6 py-5">{children}</main>
      </div>

      {tokenOpen && (
        <div
          className="fixed inset-0 z-30 flex items-center justify-center bg-slate-900/40"
          onClick={() => setTokenOpen(false)}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="token-dialog-title"
            className="w-[min(90vw,28rem)] rounded-md border border-slate-200 bg-white p-4 shadow-xl"
            onClick={(event) => event.stopPropagation()}
          >
            <h2 id="token-dialog-title" className="text-sm font-semibold text-slate-900">Token</h2>
            <p className="mt-1 text-[11px] leading-5 text-slate-500">
              保存到 localStorage['dcc.token']；JWT 模式下作为 Bearer token 发送。
            </p>
            <form onSubmit={saveToken} className="mt-3">
              <Field label="Bearer Token">
                <TextInput
                  value={tokenDraft}
                  onChange={(event) => setTokenDraft(event.target.value)}
                  placeholder="粘贴 JWT，留空并保存即清除"
                  autoFocus
                  className="font-mono text-[11px]"
                />
              </Field>
              <div className="mt-4 flex justify-end gap-2">
                <Button onClick={clearToken}>清除</Button>
                <Button type="submit" variant="primary">保存并刷新</Button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  )
}
