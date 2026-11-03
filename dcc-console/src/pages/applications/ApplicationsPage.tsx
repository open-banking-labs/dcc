import type { ColumnDef } from '@tanstack/react-table'
import { Plus } from 'lucide-react'
import { useState } from 'react'

import { applicationsApi } from '@/api/tenancy'
import { ConfirmDialog } from '@/components/common/ConfirmDialog'
import { DataTable } from '@/components/data/DataTable'
import { useToast } from '@/components/feedback/Toast'
import { FormDialog } from '@/components/form/FormDialog'
import { Field, TextField } from '@/components/form/fields'
import { PageHeader } from '@/components/layout/PageHeader'
import { ApplicationMigrationDialog } from '@/components/migration/ApplicationMigrationDialog'
import { Button } from '@/components/ui/button'
import { PermissionGate } from '@/components/common/PermissionGate'
import { PERMISSION } from '@/lib/permissions'
import { useAsync } from '@/hooks/useAsync'
import { useResourceContext } from '@/hooks/useResourceContext'
import { dash, formatDateTime } from '@/lib/format'
import type { ApplicationView } from '@/types'

interface FormState {
  code: string
  name: string
  description: string
}

const EMPTY: FormState = { code: '', name: '', description: '' }

export function ApplicationsPage() {
  const toast = useToast()
  const { reload: reloadResources } = useResourceContext()
  const { data, loading, error, reload } = useAsync(() => applicationsApi.list(), [])
  const rows = data ?? []

  const [dialogOpen, setDialogOpen] = useState(false)
  const [editing, setEditing] = useState<ApplicationView | null>(null)
  const [form, setForm] = useState<FormState>(EMPTY)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [submitting, setSubmitting] = useState(false)
  const [deleteTarget, setDeleteTarget] = useState<ApplicationView | null>(null)
  const [deleting, setDeleting] = useState(false)
  const [migrateApp, setMigrateApp] = useState<ApplicationView | null>(null)

  const openCreate = () => {
    setEditing(null)
    setForm(EMPTY)
    setErrors({})
    setDialogOpen(true)
  }
  const openEdit = (app: ApplicationView) => {
    setEditing(app)
    setForm({ code: app.code, name: app.name, description: app.description ?? '' })
    setErrors({})
    setDialogOpen(true)
  }

  const submit = async () => {
    const next: Record<string, string> = {}
    if (!form.name.trim()) next.name = '名称不能为空'
    setErrors(next)
    if (Object.keys(next).length > 0) return

    setSubmitting(true)
    try {
      if (editing) {
        await applicationsApi.update(editing.id, {
          name: form.name.trim(),
          description: form.description.trim(),
        })
        toast.success('已保存', editing.code)
      } else {
        const view = await applicationsApi.create({
          code: form.code.trim(),
          name: form.name.trim(),
          description: form.description.trim() || null,
        })
        toast.success('已创建', view.code)
      }
      setDialogOpen(false)
      reload()
      reloadResources()
    } catch (err) {
      toast.error('保存失败', err instanceof Error ? err.message : undefined)
    } finally {
      setSubmitting(false)
    }
  }

  const doDelete = async () => {
    if (!deleteTarget) return
    setDeleting(true)
    try {
      await applicationsApi.remove(deleteTarget.id)
      toast.success('已删除', deleteTarget.code)
      setDeleteTarget(null)
      reload()
      reloadResources()
    } catch (err) {
      toast.error('删除失败', err instanceof Error ? err.message : undefined)
    } finally {
      setDeleting(false)
    }
  }

  const columns: ColumnDef<ApplicationView, any>[] = [
    {
      accessorKey: 'appNo',
      header: '应用号',
      cell: ({ row }) => <span className="font-mono text-xs">{String(row.original.appNo).padStart(3, '0')}</span>,
    },
    {
      accessorKey: 'code',
      header: '编码',
      cell: ({ row }) => <span className="font-mono text-xs">{row.original.code}</span>,
    },
    { id: 'name', header: '名称', accessorFn: (row) => row.name },
    {
      id: 'description',
      header: '描述',
      accessorFn: (row) => row.description ?? '',
      cell: ({ row }) => dash(row.original.description),
    },
    {
      accessorKey: 'updatedAt',
      header: '更新时间',
      cell: ({ row }) => (
        <span className="whitespace-nowrap text-muted-foreground">
          {formatDateTime(row.original.updatedAt)}
        </span>
      ),
    },
    {
      id: 'actions',
      header: '操作',
      enableSorting: false,
      cell: ({ row }) => (
        <div className="flex justify-end gap-1">
          <PermissionGate authority={PERMISSION.migrationWrite}>
            <Button size="sm" variant="ghost" onClick={() => setMigrateApp(row.original)}>
              发起迁移
            </Button>
          </PermissionGate>
          <PermissionGate authority={PERMISSION.topologyWrite}>
            <Button size="sm" variant="ghost" onClick={() => openEdit(row.original)}>
              编辑
            </Button>
            <Button
              size="sm"
              variant="ghost"
              className="text-destructive hover:text-destructive"
              onClick={() => setDeleteTarget(row.original)}
            >
              删除
            </Button>
          </PermissionGate>
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-4 p-6">
      <PageHeader
        title="应用"
        description="租户内的应用（公共基础 / 账务系统 / 客户系统）"
        actions={
          <PermissionGate authority={PERMISSION.topologyWrite}>
          <Button size="sm" variant="primary" onClick={openCreate}>
            <Plus className="h-4 w-4" />
            新建
          </Button>
          </PermissionGate>
        }
      />

      <DataTable
        columns={columns}
        data={rows}
        loading={loading}
        error={error}
        onRetry={reload}
        emptyText="暂无数据"
      />

      <FormDialog
        open={dialogOpen}
        onOpenChange={setDialogOpen}
        title={editing ? '编辑应用' : '新建应用'}
        onSubmit={() => void submit()}
        submitting={submitting}
      >
        <Field label="编码" htmlFor="a-code" hint="留空自动生成，如 A002" error={errors.code}>
          <TextField
            id="a-code"
            value={form.code}
            onChange={(value) => setForm((prev) => ({ ...prev, code: value }))}
            disabled={editing !== null}
            placeholder="留空自动生成"
          />
        </Field>
        <Field label="名称" htmlFor="a-name" required error={errors.name}>
          <TextField
            id="a-name"
            value={form.name}
            onChange={(value) => setForm((prev) => ({ ...prev, name: value }))}
          />
        </Field>
        <Field label="描述" htmlFor="a-desc">
          <TextField
            id="a-desc"
            value={form.description}
            onChange={(value) => setForm((prev) => ({ ...prev, description: value }))}
          />
        </Field>
      </FormDialog>

      <ConfirmDialog
        open={deleteTarget !== null}
        onOpenChange={(open) => {
          if (!open) setDeleteTarget(null)
        }}
        title="删除应用"
        description={deleteTarget ? `确认删除「${deleteTarget.code}」？删除为逻辑删除（合规保留），可稍后在「审计日志」页恢复。` : undefined}
        loading={deleting}
        onConfirm={() => void doDelete()}
      />

      <ApplicationMigrationDialog
        open={migrateApp !== null}
        onOpenChange={(open) => {
          if (!open) setMigrateApp(null)
        }}
        applicationId={migrateApp?.id ?? null}
      />
    </div>
  )
}
