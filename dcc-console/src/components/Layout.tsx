import { useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import {
  BookOpen,
  Box,
  Check,
  ChevronRight,
  ClipboardList,
  Database,
  Download,
  GitBranch,
  History,
  KeyRound,
  List,
  Monitor,
  Moon,
  Rows3,
  Search,
  Settings2,
  ShieldCheck,
  Sun,
  Workflow,
} from 'lucide-react'
import { useTheme } from '../context/theme-provider'
import { cn } from '../lib/utils'
import { Button } from './ui/button'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from './ui/dialog'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuTrigger,
} from './ui/dropdown-menu'
import { Input } from './ui/input'
import { Label } from './ui/label'
import { Separator } from './ui/separator'
import {
  Sidebar,
  SidebarContent,
  SidebarFooter,
  SidebarGroup,
  SidebarGroupContent,
  SidebarGroupLabel,
  SidebarHeader,
  SidebarInset,
  SidebarMenu,
  SidebarMenuButton,
  SidebarMenuItem,
  SidebarProvider,
  SidebarRail,
  SidebarTrigger,
  useSidebar,
} from './ui/sidebar'
import { Toaster } from './ui/sonner'
import { Tooltip, TooltipContent, TooltipTrigger } from './ui/tooltip'

type NavItem = { to: string; label: string; icon: typeof Search }

const NAV_GROUPS: { title: string; items: NavItem[] }[] = [
  {
    title: '元数据',
    items: [
      { to: '/search', label: '搜索', icon: Search },
      { to: '/concepts', label: '概念', icon: BookOpen },
      { to: '/dictionaries', label: '字典', icon: List },
      { to: '/entities', label: '实体', icon: Box },
      { to: '/materializations', label: '物化', icon: Database },
      { to: '/generate', label: '生成', icon: Workflow },
      { to: '/exports', label: '导出', icon: Download },
      { to: '/ddl-scripts', label: '迁移历史', icon: History },
      { to: '/impact', label: '影响分析', icon: GitBranch },
    ],
  },
  {
    title: '治理',
    items: [
      { to: '/quality-rules', label: '质量规则', icon: ShieldCheck },
      { to: '/change-requests', label: '变更请求', icon: ClipboardList },
    ],
  },
  {
    title: '平台',
    items: [{ to: '/admin', label: '运营台', icon: Settings2 }],
  },
]

const ROUTE_LABELS: Record<string, string> = {
  search: '搜索',
  concepts: '概念',
  dictionaries: '字典',
  entities: '实体',
  materializations: '物化',
  generate: '生成',
  exports: '导出',
  'ddl-scripts': '迁移历史',
  impact: '影响分析',
  'quality-rules': '质量规则',
  'change-requests': '变更请求',
  admin: '运营台',
}

function AppSidebar() {
  const { pathname } = useLocation()
  const { setOpenMobile } = useSidebar()

  return (
    <Sidebar collapsible="icon">
      <SidebarHeader>
        <Link
          to="/"
          onClick={() => setOpenMobile(false)}
          className="flex items-center gap-2.5 rounded-md px-1.5 py-1 outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          <span className="grid size-7 shrink-0 place-items-center rounded-md bg-primary font-mono text-xs font-bold text-primary-foreground">
            D
          </span>
          <span className="grid min-w-0 group-data-[collapsible=icon]:hidden">
            <span className="truncate text-[13px] font-semibold">DCC 控制台</span>
            <span className="truncate font-mono text-[10px] text-muted-foreground">
              v2 · metadata platform
            </span>
          </span>
        </Link>
      </SidebarHeader>

      <SidebarContent>
        <nav aria-label="主导航" className="flex min-h-0 flex-1 flex-col">
          {NAV_GROUPS.map((group) => (
            <SidebarGroup key={group.title}>
              <SidebarGroupLabel>{group.title}</SidebarGroupLabel>
              <SidebarGroupContent>
                <SidebarMenu>
                  {group.items.map((item) => {
                    const active = pathname === item.to || pathname.startsWith(`${item.to}/`)
                    const Icon = item.icon
                    return (
                      <SidebarMenuItem key={item.to}>
                        <SidebarMenuButton asChild isActive={active} tooltip={item.label}>
                          <Link to={item.to} onClick={() => setOpenMobile(false)}>
                            <Icon />
                            <span>{item.label}</span>
                          </Link>
                        </SidebarMenuButton>
                      </SidebarMenuItem>
                    )
                  })}
                </SidebarMenu>
              </SidebarGroupContent>
            </SidebarGroup>
          ))}
        </nav>
      </SidebarContent>

      <SidebarFooter>
        <div className="px-2 font-mono text-[10px] leading-4 text-muted-foreground group-data-[collapsible=icon]:hidden">
          <div>API /api/v1 · /api/admin</div>
          <div>REST · MCP 同源</div>
        </div>
      </SidebarFooter>
      <SidebarRail />
    </Sidebar>
  )
}

function Breadcrumbs() {
  const { pathname } = useLocation()
  const segments = pathname.split('/').filter(Boolean)
  const current = segments[0] ?? 'search'

  return (
    <nav aria-label="面包屑" className="flex min-w-0 items-center gap-1 text-xs text-muted-foreground">
      <Link to="/" className="shrink-0 transition-colors hover:text-foreground">
        控制台
      </Link>
      <ChevronRight className="size-3.5 shrink-0 opacity-50" aria-hidden="true" />
      <span className={cn('truncate', segments.length > 1 ? '' : 'font-medium text-foreground')}>
        {ROUTE_LABELS[current] ?? current}
      </span>
      {segments.slice(1).map((segment, index) => (
        <span key={`${segment}-${index}`} className="flex min-w-0 items-center gap-1">
          <ChevronRight className="size-3.5 shrink-0 opacity-50" aria-hidden="true" />
          <span className="truncate font-medium text-foreground">{decodeURIComponent(segment)}</span>
        </span>
      ))}
    </nav>
  )
}

function ThemeSwitch() {
  const { theme, setTheme } = useTheme()
  const options = [
    { value: 'light', label: '浅色', icon: Sun },
    { value: 'dark', label: '深色', icon: Moon },
    { value: 'system', label: '跟随系统', icon: Monitor },
  ] as const

  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon" aria-label="切换主题">
          <Sun className="size-4 dark:hidden" />
          <Moon className="hidden size-4 dark:block" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end">
        <DropdownMenuLabel>主题</DropdownMenuLabel>
        {options.map((option) => (
          <DropdownMenuItem key={option.value} onClick={() => setTheme(option.value)}>
            <option.icon className="size-4" />
            {option.label}
            {theme === option.value && <Check className="ml-auto size-4" />}
          </DropdownMenuItem>
        ))}
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

function DensitySwitch() {
  const { density, setDensity } = useTheme()

  return (
    <DropdownMenu>
      <Tooltip>
        <TooltipTrigger asChild>
          <DropdownMenuTrigger asChild>
            <Button variant="ghost" size="icon" aria-label="布局密度">
              <Rows3 className="size-4" />
            </Button>
          </DropdownMenuTrigger>
        </TooltipTrigger>
        <TooltipContent>布局密度</TooltipContent>
      </Tooltip>
      <DropdownMenuContent align="end">
        <DropdownMenuLabel>GitHub 风格密度</DropdownMenuLabel>
        <DropdownMenuItem onClick={() => setDensity('default')}>
          默认
          {density === 'default' && <Check className="ml-auto size-4" />}
        </DropdownMenuItem>
        <DropdownMenuItem onClick={() => setDensity('compact')}>
          紧凑
          {density === 'compact' && <Check className="ml-auto size-4" />}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  )
}

function ConsoleHeader({ onToken }: { onToken: () => void }) {
  return (
    <header className="sticky top-0 z-30 flex h-[var(--dcc-header-h)] items-center gap-2 border-b bg-background/95 px-3 backdrop-blur supports-[backdrop-filter]:bg-background/80 lg:px-4">
      <SidebarTrigger className="-ml-1" aria-label="切换侧边栏" />
      <Separator orientation="vertical" className="mx-1 h-4" />
      <Breadcrumbs />
      <div className="ml-auto flex shrink-0 items-center gap-1">
        <Button variant="outline" size="sm" onClick={onToken} aria-label="Token 设置">
          <KeyRound className="size-3.5" />
          <span className="hidden sm:inline">Token</span>
        </Button>
        <DensitySwitch />
        <ThemeSwitch />
      </div>
    </header>
  )
}

export function Layout({ children }: { children: ReactNode }) {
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
    <SidebarProvider>
      <AppSidebar />
      <SidebarInset>
        <ConsoleHeader onToken={openToken} />
        <main id="main-content" className="min-w-0 flex-1 px-3 py-4 lg:px-6">
          <div className="mx-auto w-full max-w-[1600px] space-y-[var(--dcc-gap)]">{children}</div>
        </main>
      </SidebarInset>

      <Dialog open={tokenOpen} onOpenChange={setTokenOpen}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>Token 设置</DialogTitle>
            <DialogDescription>
              保存到 localStorage['dcc.token']；JWT 模式下作为 Bearer token 发送。
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={saveToken} className="space-y-3">
            <div className="space-y-1.5">
              <Label htmlFor="dcc-token-input">Bearer Token</Label>
              <Input
                id="dcc-token-input"
                value={tokenDraft}
                onChange={(event) => setTokenDraft(event.target.value)}
                placeholder="粘贴 JWT，留空并保存即清除"
                autoFocus
                className="font-mono text-xs"
              />
            </div>
            <DialogFooter>
              <Button type="button" variant="outline" onClick={clearToken}>
                清除
              </Button>
              <Button type="submit">保存并刷新</Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>
      <Toaster />
    </SidebarProvider>
  )
}
