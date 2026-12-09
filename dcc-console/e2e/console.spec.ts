import { expect, test, type Page } from '@playwright/test'

function uniqueCode(): string {
  return `e2e_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`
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
  const headers: Record<string, string> = { 'Content-Type': 'application/json' }
  const token = process.env.DCC_E2E_TOKEN
  if (token) headers.Authorization = `Bearer ${token}`
  const post = (path: string, data: unknown) =>
    page.request.post(`${process.env.DCC_E2E_URL ?? 'http://localhost:18090'}/api/v1${path}`, { data, headers })

  const concept = await post('/concepts', {
    code: entityCode, name: `E2E ${entityCode}`, definition: 'E2E 自动创建的概念',
  })
  expect(concept.ok(), await concept.text()).toBeTruthy()
  const dictionaryCode = `${entityCode}.id_dict`
  const dictionary = await post('/dictionaries', {
    code: dictionaryCode, name: `E2E ${entityCode} ID`, dataType: 'UUID',
    required: true, sensitivity: 'INTERNAL',
  })
  expect(dictionary.ok(), await dictionary.text()).toBeTruthy()
  const entity = await post('/entities', {
    code: entityCode,
    conceptCode: entityCode,
    name: `E2E ${entityCode}`,
    version: '1.0.0',
    fields: [{
      code: `${entityCode}.id`, name: 'ID', dictionaryCode, required: true,
      identity: true, sensitivity: 'INTERNAL',
    }],
  })
  expect(entity.ok(), await entity.text()).toBeTruthy()
  return { entityCode, targetName }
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

test('导出：创建数据字典导出后等待成功并显示下载链接', async ({ page }) => {
  await page.goto('/exports')
  await expect(page.getByRole('heading', { name: '导出', level: 1 })).toBeVisible()

  await page.getByRole('combobox', { name: '导出类型' }).click()
  await page.getByRole('option', { name: '数据字典' }).click()
  await expect(page.getByRole('combobox', { name: '格式' })).toContainText('Excel')

  await page.getByRole('button', { name: '创建', exact: true }).click()

  const succeeded = page.getByRole('row')
    .filter({ hasText: '数据字典' })
    .filter({ hasText: 'SUCCEEDED' })
    .first()
  await expect(succeeded).toBeVisible({ timeout: 20000 })
  const download = succeeded.getByRole('link', { name: '下载' })
  await expect(download).toBeVisible()
  await expect(download).toHaveAttribute('href', /\/file$/)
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
