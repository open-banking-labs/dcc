import { expect, test, type Page } from '@playwright/test'

const API_BASE = process.env.DCC_E2E_URL ?? 'http://localhost:18090'

function uniqueCode(): string {
  return `e2e_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`
}

function apiHeaders(): Record<string, string> {
  const headers: Record<string, string> = { 'Content-Type': 'application/json' }
  const token = process.env.DCC_E2E_TOKEN
  if (token) headers.Authorization = `Bearer ${token}`
  return headers
}

/** Setup writes go through the same REST API the UI uses, so tests never import app internals. */
async function apiCall<T>(page: Page, method: 'GET' | 'POST', path: string, data?: unknown): Promise<T> {
  const response = await page.request.fetch(`${API_BASE}/api/v1${path}`, {
    method,
    headers: apiHeaders(),
    data,
  })
  if (!response.ok()) {
    throw new Error(`${method} ${path} -> ${response.status()} ${await response.text()}`)
  }
  return (await response.json()) as T
}

test.beforeEach(async ({ page }) => {
  const token = process.env.DCC_E2E_TOKEN
  if (!token) return
  await page.addInitScript((value) => {
    if (location.protocol === 'http:' || location.protocol === 'https:') {
      localStorage.setItem('dcc.token', value)
    }
  }, token)
})

async function createConcept(page: Page, code: string): Promise<void> {
  await page.goto('/concepts')
  await expect(page.getByRole('heading', { name: '概念', level: 1 })).toBeVisible()
  await page.getByLabel('编码 *', { exact: true }).fill(code)
  await page.getByLabel('名称 *', { exact: true }).fill(`E2E 概念 ${code}`)
  await page.getByLabel('定义', { exact: true }).fill('E2E 自动创建的概念')
  await page.getByRole('button', { name: '创建概念' }).click()

  const conceptTable = page.getByRole('table').filter({
    has: page.getByRole('columnheader', { name: '编码', exact: true }),
  })
  await expect(conceptTable.getByRole('link', { name: code })).toBeVisible()
}

async function prepareMaterializationFixture(page: Page): Promise<{ entityCode: string; targetName: string }> {
  const entityCode = uniqueCode()
  const targetName = `${entityCode}_target`
  await apiCall(page, 'POST', '/concepts', {
    code: entityCode, name: `E2E ${entityCode}`, definition: 'E2E 自动创建的概念',
  })
  const dictionaryCode = `${entityCode}.id_dict`
  await apiCall(page, 'POST', '/dictionaries', {
    code: dictionaryCode, name: `E2E ${entityCode} ID`, dataType: 'UUID',
    required: true, sensitivity: 'INTERNAL',
  })
  await apiCall(page, 'POST', '/entities', {
    code: entityCode,
    conceptCode: entityCode,
    name: `E2E ${entityCode}`,
    version: '1.0.0',
    fields: [{
      code: `${entityCode}.id`, name: 'ID', dictionaryCode, required: true,
      identity: true, sensitivity: 'INTERNAL',
    }],
  })
  return { entityCode, targetName }
}

interface PendingChangeFixture {
  entityCode: string
  changeRequestId: string
}

/**
 * Published entity with two fields, then a removal of the non-identity field.
 * Removing any published field is breaking, so the apply returns a PENDING change request.
 */
async function preparePendingChangeRequest(page: Page): Promise<PendingChangeFixture> {
  const entityCode = uniqueCode()
  await apiCall(page, 'POST', '/concepts', {
    code: entityCode, name: `E2E ${entityCode}`, definition: 'E2E 变更请求夹具',
  })
  const identityDictionary = `${entityCode}.id_dict`
  const labelDictionary = `${entityCode}.label_dict`
  await apiCall(page, 'POST', '/dictionaries', {
    code: identityDictionary, name: `E2E ${entityCode} ID`, dataType: 'UUID',
    required: true, sensitivity: 'INTERNAL',
  })
  await apiCall(page, 'POST', '/dictionaries', {
    code: labelDictionary, name: `E2E ${entityCode} Label`, dataType: 'STRING',
    length: 64, sensitivity: 'INTERNAL',
  })
  await apiCall(page, 'POST', '/entities', {
    code: entityCode,
    conceptCode: entityCode,
    name: `E2E ${entityCode}`,
    version: '1.0.0',
    fields: [
      {
        code: `${entityCode}.id`, name: 'ID', dictionaryCode: identityDictionary, required: true,
        identity: true, sensitivity: 'INTERNAL',
      },
      {
        code: `${entityCode}.label`, name: 'Label', dictionaryCode: labelDictionary,
        required: false, sensitivity: 'INTERNAL',
      },
    ],
  })
  await apiCall(page, 'POST', `/entities/${encodeURIComponent(entityCode)}/publish`)

  const applied = await apiCall<{ status: string; changeKind: string; changeRequestId: string | null }>(
    page,
    'POST',
    '/entities',
    {
      code: entityCode,
      conceptCode: entityCode,
      baseVersion: '1.0.0',
      mode: 'EXTEND',
      message: 'e2e: remove published label field',
      removeFields: [`${entityCode}.label`],
    },
  )
  expect(applied.status).toBe('PENDING_APPROVAL')
  expect(applied.changeKind).toBe('BREAKING')
  expect(applied.changeRequestId).toBeTruthy()
  return { entityCode, changeRequestId: applied.changeRequestId as string }
}

/**
 * Materializes HASH(4), extends the entity to 1.1.0 and materializes HASH(8).
 * PostgreSQL cannot repartition HASH in place, so the second script is a review plan.
 */
async function prepareRequiresReviewScript(page: Page): Promise<{
  applicationCode: string
  targetName: string
}> {
  const entityCode = uniqueCode()
  const applicationCode = 'e2e_app'
  const targetName = `${entityCode}_target`
  await apiCall(page, 'POST', '/concepts', {
    code: entityCode, name: `E2E ${entityCode}`, definition: 'E2E 自动创建的概念',
  })
  const identityDictionary = `${entityCode}.id_dict`
  const noteDictionary = `${entityCode}.note_dict`
  await apiCall(page, 'POST', '/dictionaries', {
    code: identityDictionary, name: `E2E ${entityCode} ID`, dataType: 'UUID',
    required: true, sensitivity: 'INTERNAL',
  })
  await apiCall(page, 'POST', '/dictionaries', {
    code: noteDictionary, name: `E2E ${entityCode} Note`, dataType: 'STRING',
    length: 64, sensitivity: 'INTERNAL',
  })
  await apiCall(page, 'POST', '/entities', {
    code: entityCode,
    conceptCode: entityCode,
    name: `E2E ${entityCode}`,
    version: '1.0.0',
    fields: [{
      code: `${entityCode}.id`, name: 'ID', dictionaryCode: identityDictionary,
      required: true, identity: true, sensitivity: 'INTERNAL',
    }],
  })
  await apiCall(page, 'POST', '/materializations', {
    entityCode,
    entityVersion: '1.0.0',
    applicationCode,
    targetKind: 'TABLE',
    targetName,
    dialectCode: 'POSTGRESQL',
    fieldMappings: [{ fieldCode: `${entityCode}.id`, targetField: 'id' }],
    placement: { partitioning: { keyField: `${entityCode}.id`, type: 'HASH', count: 4 } },
  })

  const extended = await apiCall<{ version: string; status: string }>(page, 'POST', '/entities', {
    code: entityCode,
    conceptCode: entityCode,
    baseVersion: '1.0.0',
    mode: 'EXTEND',
    message: 'e2e: add optional note field for requiresReview script',
    addFields: [{
      code: `${entityCode}.note`, name: 'Note', dictionaryCode: noteDictionary,
      required: false, sensitivity: 'INTERNAL',
    }],
  })
  expect(extended.version).toBe('1.1.0')

  await apiCall(page, 'POST', '/materializations', {
    entityCode,
    entityVersion: '1.1.0',
    applicationCode,
    targetKind: 'TABLE',
    targetName,
    dialectCode: 'POSTGRESQL',
    fieldMappings: [{ fieldCode: `${entityCode}.id`, targetField: 'id' }],
    placement: { partitioning: { keyField: `${entityCode}.id`, type: 'HASH', count: 8 } },
  })
  return { applicationCode, targetName }
}

test('首页加载：侧边栏与标题可见', async ({ page }) => {
  await page.goto('/')

  await expect(page).toHaveURL(/\/search$/)
  await expect(page).toHaveTitle('DCC 元数据控制台')
  const sidebar = page.getByRole('complementary')
  await expect(sidebar).toBeVisible()
  await expect(sidebar.getByText('DCC 控制台')).toBeVisible()
  await expect(page.getByRole('heading', { name: '搜索', level: 1 })).toBeVisible()
})

test('创建概念：唯一编码创建后出现在列表', async ({ page }) => {
  const code = uniqueCode()
  await createConcept(page, code)
})

test('JWT 模式创建概念', async ({ page }) => {
  const token = process.env.DCC_E2E_TOKEN
  test.skip(!token, '需要设置 DCC_E2E_TOKEN')

  const authHeaders: (string | undefined)[] = []
  page.on('request', (request) => {
    if (request.url().includes('/api/v1/')) authHeaders.push(request.headers()['authorization'])
  })

  const code = uniqueCode()
  await createConcept(page, code)

  await expect.poll(() => page.evaluate(() => localStorage.getItem('dcc.token'))).toBe(token)
  expect(authHeaders.length).toBeGreaterThan(0)
  expect(authHeaders.every((header) => header === `Bearer ${token}`)).toBe(true)
})

test('搜索：按唯一编码可搜到刚创建的概念', async ({ page }) => {
  const code = uniqueCode()
  await createConcept(page, code)

  await page.getByRole('navigation').getByRole('link', { name: '搜索' }).click()
  await expect(page.getByRole('heading', { name: '搜索', level: 1 })).toBeVisible()
  await page.getByLabel('关键词', { exact: true }).fill(code)
  await page.getByRole('button', { name: '搜索', exact: true }).click()

  const results = page.getByRole('table')
  await expect(results.getByRole('link', { name: code })).toBeVisible()
})

test('导出：创建数据字典导出后按本次任务 id 定位行并显示下载链接', async ({ page }) => {
  await page.goto('/exports')
  await expect(page.getByRole('heading', { name: '导出', level: 1 })).toBeVisible()

  await page.getByRole('combobox', { name: '导出类型' }).click()
  await page.getByRole('option', { name: '数据字典' }).click()
  await expect(page.getByRole('combobox', { name: '格式' })).toContainText('Excel')

  const createdResponse = page.waitForResponse((response) =>
    response.request().method() === 'POST' && response.url().endsWith('/api/v1/exports'),
  )
  await page.getByRole('button', { name: '创建', exact: true }).click()
  const response = await createdResponse
  if (!response.ok()) throw new Error(`create export -> ${response.status()} ${await response.text()}`)
  const created = (await response.json()) as { exportId: string }
  expect(created.exportId).toBeTruthy()

  // 只认本次创建的任务：下载 href 必须带这个 exportId，不再匹配“任意 SUCCEEDED 行”。
  const download = page.locator(`a[href="/api/v1/exports/${created.exportId}/file"]`)
  await expect(download).toBeVisible({ timeout: 20000 })
  await expect(download).toHaveAttribute('aria-label', '下载')
  const row = page.getByRole('row').filter({ has: download })
  await expect(row).toBeVisible()
  await expect(row).toContainText('数据字典')
  await expect(row).toContainText('SUCCEEDED')
})

test('物化：不启用 placement 仍可创建，提交 placement=null', async ({ page }) => {
  const { entityCode, targetName } = await prepareMaterializationFixture(page)
  const submitted: unknown[] = []
  page.on('request', (request) => {
    if (request.method() === 'POST' && request.url().includes('/api/v1/materializations')) {
      submitted.push(JSON.parse(request.postData() ?? '{}'))
    }
  })

  await page.goto('/materializations')
  await expect(page.getByRole('heading', { name: '物化', level: 1 })).toBeVisible()
  const placementSection = page.getByTestId('placement-section')
  await expect(placementSection).not.toHaveAttribute('open', '')
  await page.getByLabel('应用编码', { exact: true }).fill('e2e_app')
  await page.getByRole('button', { name: '过滤' }).click()

  await page.getByLabel('实体编码 *', { exact: true }).fill(entityCode)
  await page.getByLabel('实体版本 *', { exact: true }).fill('1.0.0')
  await page.getByLabel('应用编码 *', { exact: true }).fill('e2e_app')
  await page.getByLabel('目标名称 *', { exact: true }).fill(targetName)
  await page.getByRole('button', { name: '+ 添加' }).click()
  await page.getByPlaceholder('字段编码').fill(`${entityCode}.id`)
  await page.getByPlaceholder('目标字段').fill('id')
  await page.getByRole('button', { name: '提交物化映射' }).click()

  await expect(page.getByText(/materializationId:/)).toBeVisible({ timeout: 20000 })
  await expect(page.getByTestId('placement-summary')).toHaveText('—')
  expect(submitted).toHaveLength(1)
  expect((submitted[0] as { placement: unknown }).placement).toBeNull()

  const materializations = page.getByRole('table').filter({
    has: page.getByRole('columnheader', { name: 'Placement', exact: true }),
  })
  await expect(materializations.getByRole('row').filter({ hasText: targetName })).toContainText('—')
})

test('变更请求：API 准备 PENDING，页面批准后状态变为 APPROVED', async ({ page }) => {
  const { changeRequestId } = await preparePendingChangeRequest(page)

  await page.goto('/change-requests')
  await expect(page.getByRole('heading', { name: '变更请求', level: 1 })).toBeVisible()

  const row = page.getByRole('row').filter({ hasText: changeRequestId })
  await expect(row).toBeVisible()
  await expect(row).toContainText('PENDING')

  await row.getByRole('button', { name: '批准' }).click()
  await page.getByLabel('操作人 actor *', { exact: true }).fill('e2e-approver')

  const approveResponse = page.waitForResponse((response) =>
    response.request().method() === 'POST'
    && response.url().includes(`/change-requests/${changeRequestId}/approve`),
  )
  await page.getByRole('button', { name: '确认批准' }).click()
  const approved = await approveResponse
  if (!approved.ok()) throw new Error(`approve -> ${approved.status()} ${await approved.text()}`)

  // 列表默认过滤 PENDING，批准后该行离开当前过滤；切到 APPROVED 再断言最终状态。
  const approvedTab = page.getByRole('tab', { name: 'APPROVED', exact: true })
  await approvedTab.click()
  await expect(row).toBeVisible({ timeout: 10000 })
  await expect(row).toContainText('APPROVED')
})

test('生成：物化后选择 DDL，预览出现 CREATE TABLE 与 model@sha256', async ({ page }) => {
  const { entityCode, targetName } = await prepareMaterializationFixture(page)
  await apiCall(page, 'POST', `/entities/${encodeURIComponent(entityCode)}/publish`)
  await apiCall(page, 'POST', '/materializations', {
    entityCode,
    entityVersion: '1.0.0',
    applicationCode: 'e2e_app',
    targetKind: 'TABLE',
    targetName,
    fieldMappings: [{ fieldCode: `${entityCode}.id`, targetField: 'id' }],
  })

  await page.goto('/generate')
  await expect(page.getByRole('heading', { name: '生成', level: 1 })).toBeVisible()
  await page.getByLabel('实体编码 *', { exact: true }).fill(entityCode)
  await page.getByLabel('实体版本 *', { exact: true }).fill('1.0.0')
  await page.getByLabel('应用编码 *', { exact: true }).fill('e2e_app')
  await page.getByLabel('目标名称 *', { exact: true }).fill(targetName)

  // 目标类型是第一个 combobox，格式是第二个；显式选择 DDL。
  await page.getByRole('combobox').nth(1).click()
  await page.getByRole('option', { name: 'DDL' }).click()
  await page.getByRole('button', { name: '生成预览' }).click()

  await expect(page.getByText(/model@sha256:[0-9a-f]{64}/).first()).toBeVisible({ timeout: 20000 })
  const preview = page.locator('pre').filter({ hasText: 'CREATE TABLE' })
  await expect(preview).toBeVisible()
  await expect(preview).toContainText(targetName)
})

test('错误态：API 返回 500 时显示可读错误提示且页面不白屏', async ({ page }) => {
  const errorBody = { code: 'INTERNAL_ERROR', message: '变更请求服务暂时不可用' }
  await page.route('**/api/v1/change-requests**', (route) => route.fulfill({
    status: 500,
    contentType: 'application/json',
    body: JSON.stringify(errorBody),
  }))

  await page.goto('/change-requests')
  await expect(page.getByRole('heading', { name: '变更请求', level: 1 })).toBeVisible()
  await expect(page.getByRole('complementary')).toBeVisible()

  const alert = page.getByRole('alert')
  await expect(alert).toBeVisible()
  await expect(alert).toContainText('请求失败')
  await expect(alert).toContainText('INTERNAL_ERROR')
  await expect(alert).toContainText('变更请求服务暂时不可用')
  await expect(alert).toContainText('HTTP 500')
})

test('迁移历史：需人工复核脚本显示徽章并可打开 SQL', async ({ page }) => {
  const { applicationCode, targetName } = await prepareRequiresReviewScript(page)

  await page.goto('/ddl-scripts')
  await expect(page).toHaveURL(/\/ddl-scripts$/)
  await expect(page.getByRole('heading', { name: '迁移历史', level: 1 })).toBeVisible()
  await expect(page.getByRole('navigation').getByRole('link', { name: '迁移历史' })).toBeVisible()

  await page.getByRole('combobox', { name: '应用' }).click()
  await page.getByRole('option', { name: applicationCode }).click()
  await page.getByLabel('目标引用').fill(targetName)
  await page.getByLabel('只看需人工复核').check()

  const row = page.getByRole('row')
    .filter({ hasText: targetName })
    .filter({ hasText: '需人工复核' })
  await expect(row).toBeVisible()
  await expect(row).toContainText('V002')
  await expect(row).toContainText('1.0.0 → 1.1.0')

  await row.getByRole('button', { name: '查看脚本' }).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog).toBeVisible()
  await expect(dialog).toContainText('-- requires-review: HASH 分区数变化 4 -> 8')
  await expect(dialog.getByRole('button', { name: '复制' })).toBeVisible()
})

test('运营台：可打开并显示租户列表表头', async ({ page }) => {
  await page.goto('/')
  await page.getByRole('link', { name: '运营台' }).click()

  await expect(page).toHaveURL(/\/admin$/)
  await expect(page.getByRole('heading', { name: '运营台', level: 1 })).toBeVisible()
  await expect(page.getByRole('heading', { name: '租户列表', level: 2 })).toBeVisible()

  const tenants = page.getByRole('table').filter({
    has: page.getByRole('columnheader', { name: '套餐', exact: true }),
  })
  for (const header of ['编码', '名称', '状态', '套餐']) {
    await expect(tenants.getByRole('columnheader', { name: header, exact: true })).toBeVisible()
  }
})
