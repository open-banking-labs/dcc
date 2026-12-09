import { Children, isValidElement } from 'react'
import type { ButtonHTMLAttributes, InputHTMLAttributes, ReactNode, TextareaHTMLAttributes } from 'react'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from './ui/card'
import { Badge as BadgePrimitive } from './ui/badge'
import { Button as ButtonPrimitive } from './ui/button'
import { Input } from './ui/input'
import { Label } from './ui/label'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from './ui/select'
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from './ui/table'
import { Textarea } from './ui/textarea'
import { cn } from '../lib/utils'

/** 页面级组合组件：统一把现有表单/列表搬到 shadcn/ui 原语之上，API 保持不变。 */

export function PageHeader({
  title,
  description,
  actions,
}: {
  title: string
  description?: string
  actions?: ReactNode
}) {
  return (
    <div className="flex flex-wrap items-start justify-between gap-3">
      <div className="min-w-0">
        <h1 className="text-xl font-semibold tracking-tight text-foreground">{title}</h1>
        {description && (
          <p className="mt-1 max-w-3xl text-xs leading-5 text-muted-foreground">{description}</p>
        )}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </div>
  )
}

export function Panel({
  title,
  subtitle,
  actions,
  children,
  className = '',
}: {
  title: string
  subtitle?: string
  actions?: ReactNode
  children: ReactNode
  className?: string
}) {
  return (
    <Card className={cn('gap-0 overflow-hidden py-0 shadow-sm', className)}>
      <CardHeader className="flex min-h-10 flex-row items-center justify-between gap-3 space-y-0 border-b bg-muted/30 px-3 py-2">
        <div className="min-w-0">
          <CardTitle className="text-sm">
            <h2 className="inline">{title}</h2>
          </CardTitle>
          {subtitle && (
            <CardDescription className="mt-0.5 truncate font-mono text-[10px]">
              {subtitle}
            </CardDescription>
          )}
        </div>
        {actions && <div className="flex shrink-0 items-center gap-2">{actions}</div>}
      </CardHeader>
      <CardContent className="p-[var(--dcc-pad)]">{children}</CardContent>
    </Card>
  )
}

export function Field({
  label,
  hint,
  children,
  className = '',
}: {
  label: string
  hint?: string
  children: ReactNode
  className?: string
}) {
  return (
    <Label className={cn('block space-y-1.5', className)}>
      <span className="block text-xs font-medium text-muted-foreground">{label}</span>
      {children}
      {hint && <span className="block text-[10px] leading-4 text-muted-foreground/70">{hint}</span>}
    </Label>
  )
}

export function TextInput(props: InputHTMLAttributes<HTMLInputElement>) {
  return <Input {...props} className={cn('h-8 text-sm', props.className)} />
}

export function TextArea(props: TextareaHTMLAttributes<HTMLTextAreaElement>) {
  return (
    <Textarea
      {...props}
      className={cn('min-h-16 resize-y font-mono text-xs', props.className)}
    />
  )
}

const EMPTY_OPTION = '__dcc_empty_option__'

type SelectInputProps = {
  value?: string | number
  onChange?: (event: { target: { value: string } }) => void
  children?: ReactNode
  className?: string
  disabled?: boolean
  'aria-label'?: string
}

/** 把 shadcn/Radix Select 接到现有页面的 <option> 声明式用法上。 */
export function SelectInput({
  value,
  onChange,
  children,
  className,
  disabled,
  'aria-label': ariaLabel,
}: SelectInputProps) {
  const options = Children.toArray(children)
    .filter((child) => isValidElement(child) && child.type === 'option')
    .map((child) => {
      const props = (child as { props: { value?: string | number; children?: ReactNode } }).props
      const raw = String(props.value ?? '')
      return { value: raw === '' ? EMPTY_OPTION : raw, label: props.children }
    })
  const selected = String(value ?? '') === '' ? EMPTY_OPTION : String(value)

  return (
    <Select
      value={selected}
      disabled={disabled}
      onValueChange={(next) => onChange?.({ target: { value: next === EMPTY_OPTION ? '' : next } })}
    >
      <SelectTrigger aria-label={ariaLabel} className={cn('h-8 w-full text-xs', className)}>
        <SelectValue />
      </SelectTrigger>
      <SelectContent>
        {options.map((option) => (
          <SelectItem key={option.value} value={option.value}>
            {option.label}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  )
}

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: 'primary' | 'secondary' | 'ghost'
}

export function Button({ variant = 'secondary', className = '', type = 'button', ...props }: ButtonProps) {
  const variantMap = {
    primary: 'default',
    secondary: 'outline',
    ghost: 'ghost',
  } as const
  return (
    <ButtonPrimitive
      type={type}
      size="sm"
      variant={variantMap[variant]}
      className={cn('h-7 text-xs', className)}
      {...props}
    />
  )
}

const TONE_CLASSES = {
  slate: 'border-border bg-muted text-muted-foreground',
  green: 'border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300',
  amber: 'border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300',
  red: 'border-destructive/30 bg-destructive/10 text-destructive dark:text-red-300',
  blue: 'border-sky-500/30 bg-sky-500/10 text-sky-700 dark:text-sky-300',
} as const

export function Badge({
  children,
  tone = 'slate',
  className = '',
}: {
  children: ReactNode
  tone?: keyof typeof TONE_CLASSES
  className?: string
}) {
  return (
    <BadgePrimitive
      variant="outline"
      className={cn('rounded px-1.5 py-0 font-mono text-[10px]', TONE_CLASSES[tone], className)}
    >
      {children}
    </BadgePrimitive>
  )
}

export function StatusBadge({ value }: { value: string | null | undefined }) {
  const tone: keyof typeof TONE_CLASSES = value === 'ACTIVE' || value === 'COMPATIBLE' ? 'green'
    : value === 'DRAFT' || value === 'PENDING_APPROVAL' ? 'amber'
      : value === 'BREAKING' || value === 'ERROR' ? 'red' : 'slate'
  return <Badge tone={tone}>{value ?? '—'}</Badge>
}

export interface Column<T> {
  header: string
  cell: (row: T) => ReactNode
  className?: string
}

export function DataTable<T>({
  columns,
  rows,
  rowKey,
}: {
  columns: Column<T>[]
  rows: readonly T[]
  rowKey: (row: T) => string
}) {
  return (
    <div className="overflow-hidden rounded-md border border-border">
      <Table className="text-xs [&_th]:h-9 [&_th]:bg-muted/50 [&_th]:text-[11px] [&_th]:uppercase [&_th]:tracking-wide [&_th]:text-muted-foreground">
        <TableHeader>
          <TableRow className="hover:bg-muted/50">
            {columns.map((column, index) => (
              <TableHead key={`${column.header}-${index}`} className={cn('px-2.5', column.className)}>
                {column.header}
              </TableHead>
            ))}
          </TableRow>
        </TableHeader>
        <TableBody>
          {rows.map((row) => (
            <TableRow key={rowKey(row)} className="align-top hover:bg-muted/40">
              {columns.map((column, index) => (
                <TableCell key={`${column.header}-${index}`} className={cn('px-2.5 py-[var(--dcc-cell-y)]', column.className)}>
                  {column.cell(row)}
                </TableCell>
              ))}
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </div>
  )
}

export function KeyValue({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex gap-3 border-b border-border/70 py-1.5 last:border-0">
      <span className="w-28 shrink-0 text-xs text-muted-foreground">{label}</span>
      <span className="min-w-0 flex-1 break-words text-xs text-foreground">{children}</span>
    </div>
  )
}

export function Mono({ children }: { children: ReactNode }) {
  return <span className="font-mono text-xs text-foreground">{children}</span>
}

export function Hint({ children }: { children: ReactNode }) {
  return (
    <p className="mb-3 rounded-md border border-border bg-muted/40 px-2.5 py-1.5 text-[11px] leading-5 text-muted-foreground">
      {children}
    </p>
  )
}
