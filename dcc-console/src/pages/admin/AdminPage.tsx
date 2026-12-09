import { useState } from 'react'
import type { FormEvent } from 'react'
import { api } from '../../api/endpoints'
import type { Invoice, TenantRow } from '../../api/types'
import { ApiErrorView } from '../../components/ApiError'
import { AsyncView } from '../../components/AsyncView'
import { Badge, Button, Column, DataTable, Field, PageHeader, Panel, StatusBadge, TextInput } from '../../components/ui'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '../../components/ui/tabs'
import { useAsyncData } from '../../hooks/useAsyncData'

const EMPTY_TENANT = { code: '', name: '', planCode: '' }

const money = (cents: number) => `${(cents / 100).toFixed(2)} 元`

export default function AdminPage() {
  const tenants = useAsyncData(() => api.listTenants(), [])
  const [tenantForm, setTenantForm] = useState(EMPTY_TENANT)
  const [selected, setSelected] = useState('')
  const [period, setPeriod] = useState('')
  const [usagePeriod, setUsagePeriod] = useState('')
  const [invoiceNonce, setInvoiceNonce] = useState(0)
  const [error, setError] = useState<unknown>(null)
  const [busy, setBusy] = useState<string | null>(null)

  const usage = useAsyncData(
    () => selected ? api.tenantUsage(selected, usagePeriod) : Promise.resolve<Record<string, number>>({}),
    [selected, usagePeriod],
  )
  const invoices = useAsyncData(
    () => selected ? api.listInvoices(selected) : Promise.resolve<Invoice[]>([]),
    [selected, invoiceNonce],
  )

  const updateTenantForm = (key: keyof typeof EMPTY_TENANT, value: string) =>
    setTenantForm((current) => ({ ...current, [key]: value }))

  const run = (key: string, task: () => Promise<unknown>) => {
    setBusy(key)
    setError(null)
    task().catch(setError).finally(() => setBusy(null))
  }

  const createTenant = (event: FormEvent) => {
    event.preventDefault()
    run('create-tenant', () => api.createTenant({
      code: tenantForm.code.trim(),
      name: tenantForm.name.trim(),
      planCode: tenantForm.planCode.trim(),
    }).then((tenant) => {
      setTenantForm(EMPTY_TENANT)
      setSelected(tenant.code)
      tenants.reload()
    }))
  }

  const queryUsage = (event: FormEvent) => {
    event.preventDefault()
    setUsagePeriod(period.trim())
    usage.reload()
  }

  const generateInvoice = () => {
    if (!selected) return
    run('generate-invoice', () => api.generateInvoice(selected, period.trim())
      .then(() => setInvoiceNonce((value) => value + 1)))
  }

  const payInvoice = (invoice: Invoice) => {
    const tenant = selected
    if (!tenant) return
    const key = `pay-${invoice.id}`
    run(key, () => api.payInvoice(tenant, invoice.id)
      .then(() => setInvoiceNonce((value) => value + 1)))
  }

  const tenantColumns: Column<TenantRow>[] = [
    { header: '编码', cell: (tenant) => <span className="font-mono">{tenant.code}</span> },
    { header: '名称', cell: (tenant) => tenant.name },
    { header: '状态', cell: (tenant) => <StatusBadge value={tenant.status} /> },
    { header: '套餐', cell: (tenant) => <Badge tone="blue">{tenant.planCode}</Badge> },
    {
      header: '操作',
      cell: (tenant) => (
        <Button variant={selected === tenant.code ? 'primary' : 'secondary'} onClick={() => setSelected(tenant.code)}>
          {selected === tenant.code ? '当前租户' : '查看'}
        </Button>
      ),
    },
  ]

  const usageColumns: Column<[string, number]>[] = [
    { header: '指标', cell: (entry) => <span className="font-mono">{entry[0]}</span> },
    { header: '数量', cell: (entry) => <span className="font-mono">{entry[1]}</span> },
  ]

  const invoiceColumns: Column<Invoice>[] = [
    { header: 'ID', cell: (invoice) => <span className="font-mono text-[10px] text-muted-foreground">{invoice.id}</span> },
    { header: '期间', cell: (invoice) => <span className="font-mono">{invoice.period}</span> },
    {
      header: '账单行',
      cell: (invoice) => invoice.lines.length
        ? invoice.lines.map((line) => <Badge key={line.metric} className="mr-1">{line.metric} × {line.quantity}</Badge>)
        : '—',
    },
    { header: '总额', cell: (invoice) => <span className="font-mono">{money(invoice.totalCents)}</span> },
    { header: '状态', cell: (invoice) => <StatusBadge value={invoice.status} /> },
    {
      header: '操作',
      cell: (invoice) => invoice.status === 'ISSUED'
        ? <Button
            variant="secondary"
            title="仅用于演示的假支付"
            disabled={busy === `pay-${invoice.id}`}
            onClick={() => payInvoice(invoice)}
          >
            {busy === `pay-${invoice.id}` ? '模拟支付中…' : '模拟支付'}
          </Button>
        : '—',
    },
  ]

  return (
    <>
      <PageHeader
        title="运营台"
        description={selected ? `平台面 · 当前租户 ${selected}；用量与账单均来自 /api/admin` : '平台面 · 选择租户后查看用量与账单。'}
      />
      {error !== null && <div className="mb-4"><ApiErrorView error={error} /></div>}

      <div className="grid items-start gap-4 xl:grid-cols-[minmax(0,1fr)_340px]">
        <div className="space-y-4">
          <Panel title="租户列表" subtitle="GET /api/admin/tenants" actions={<Button onClick={tenants.reload}>刷新</Button>}>
            <AsyncView state={tenants} emptyTitle="还没有租户" emptyDescription="使用右侧表单创建第一个租户。">
              {(data) => <DataTable columns={tenantColumns} rows={data} rowKey={(tenant) => tenant.code} />}
            </AsyncView>
          </Panel>

          <Tabs defaultValue="usage" className="space-y-3">
            <TabsList>
              <TabsTrigger value="usage">租户用量</TabsTrigger>
              <TabsTrigger value="invoices">账单</TabsTrigger>
            </TabsList>
            <TabsContent value="usage">
            <Panel title="租户用量" subtitle="GET /api/admin/tenants/{code}/usage?period=">
              <form onSubmit={queryUsage} className="mb-3 flex flex-wrap items-end gap-2">
                <Field label="期间 period" className="min-w-40 flex-1">
                  <TextInput value={period} onChange={(event) => setPeriod(event.target.value)} placeholder="留空取当前月" className="font-mono" />
                </Field>
                <Button type="submit" variant="primary" disabled={!selected}>查询用量</Button>
              </form>
              <AsyncView
                state={usage}
                emptyTitle={selected ? '该期间暂无用量' : '请先选择租户'}
                isEmpty={(data) => Object.keys(data).length === 0}
              >
                {(data) => <DataTable columns={usageColumns} rows={Object.entries(data)} rowKey={(entry) => entry[0]} />}
              </AsyncView>
            </Panel>
            </TabsContent>
            <TabsContent value="invoices">
            <Panel
              title="账单"
              subtitle="POST / GET /api/admin/tenants/{code}/invoices"
              actions={<Button variant="primary" onClick={generateInvoice} disabled={!selected || busy === 'generate-invoice'}>
                {busy === 'generate-invoice' ? '生成中…' : '生成账单'}
              </Button>}
            >
              <AsyncView state={invoices} emptyTitle={selected ? '还没有账单' : '请先选择租户'} emptyDescription="生成账单后会显示在这里。">
                {(data) => <DataTable columns={invoiceColumns} rows={data} rowKey={(invoice) => invoice.id} />}
              </AsyncView>
            </Panel>
            </TabsContent>
          </Tabs>
        </div>

        <Panel title="创建租户" subtitle="POST /api/admin/tenants">
          <form onSubmit={createTenant} className="space-y-3">
            <Field label="编码 *">
              <TextInput required value={tenantForm.code} onChange={(event) => updateTenantForm('code', event.target.value)} placeholder="acme" className="font-mono" />
            </Field>
            <Field label="名称 *">
              <TextInput required value={tenantForm.name} onChange={(event) => updateTenantForm('name', event.target.value)} placeholder="ACME 银行" />
            </Field>
            <Field label="套餐编码" hint="留空由后端使用默认套餐">
              <TextInput value={tenantForm.planCode} onChange={(event) => updateTenantForm('planCode', event.target.value)} placeholder="free" className="font-mono" />
            </Field>
            <Button type="submit" variant="primary" disabled={busy === 'create-tenant'} className="w-full">
              {busy === 'create-tenant' ? '提交中…' : '创建租户'}
            </Button>
          </form>
        </Panel>
      </div>
    </>
  )
}
