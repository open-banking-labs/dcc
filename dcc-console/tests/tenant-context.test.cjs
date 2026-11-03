const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const vm = require('node:vm')
const ts = require('typescript')

function load(relativePath) {
  const source = readFileSync(path.join(__dirname, '../src', relativePath), 'utf8')
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  })
  const exports = {}
  vm.runInNewContext(outputText, { exports, require: () => ({}) })
  return exports
}

function memoryStorage(initial = {}) {
  const values = new Map(Object.entries(initial))
  return {
    getItem: (key) => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, value),
    removeItem: (key) => values.delete(key),
    values,
  }
}

const {
  clearLegacyScopeKeys,
  clearScopedSelection,
  readScopedNumber,
  readScopedString,
  scopedStorageKey,
  scopeHeader,
  writeScopedString,
} = load('lib/resourceScope.ts')
const { tenantSetupState, isTenantWorkspacePath } = load('lib/tenantSetup.ts')

test('resource selections are isolated by tenant and subject', () => {
  const storage = memoryStorage()
  writeScopedString(storage, 'tenant-a', 'alice', 'environmentId', '7')
  writeScopedString(storage, 'tenant-a', 'alice', 'environmentCode', 'DEV')

  assert.equal(readScopedNumber(storage, 'tenant-a', 'alice', 'environmentId'), 7)
  assert.equal(readScopedString(storage, 'tenant-a', 'alice', 'environmentCode'), 'DEV')
  assert.equal(readScopedNumber(storage, 'tenant-b', 'alice', 'environmentId'), null)
  assert.equal(readScopedString(storage, 'tenant-a', 'bob', 'environmentCode'), null)
  assert.equal(scopedStorageKey(null, 'alice', 'environmentId'), null)
  assert.notEqual(
    scopedStorageKey('tenant-a', 'alice', 'environmentId'),
    scopedStorageKey('tenant-b', 'alice', 'environmentId'),
  )
})

test('clearing a selection and legacy keys cannot leave a stale scope header', () => {
  const storage = memoryStorage({
    'dcc.environmentCode': 'OLD',
    'dcc.applicationCode': 'OLD',
  })
  writeScopedString(storage, 'tenant-a', 'alice', 'environmentId', '7')
  writeScopedString(storage, 'tenant-a', 'alice', 'applicationId', '9')
  writeScopedString(storage, 'tenant-a', 'alice', 'environmentCode', 'DEV')
  writeScopedString(storage, 'tenant-a', 'alice', 'applicationCode', 'CORE')

  assert.equal(scopeHeader('DEV', 'CORE'), 'environment=DEV;application=CORE')
  assert.equal(scopeHeader(null, null), null)

  clearScopedSelection(storage, 'tenant-a', 'alice')
  clearLegacyScopeKeys(storage)
  assert.equal(readScopedNumber(storage, 'tenant-a', 'alice', 'environmentId'), null)
  assert.equal(readScopedString(storage, 'tenant-a', 'alice', 'applicationCode'), null)
  assert.equal(storage.values.size, 0)
})

test('setup is required only after a successful load with a missing resource', () => {
  const empty = { environments: [], applications: [] }
  assert.equal(tenantSetupState({ ...empty, loading: true, error: null }), 'loading')
  assert.equal(tenantSetupState({ ...empty, loading: false, error: 'offline' }), 'error')
  assert.equal(tenantSetupState({ ...empty, loading: false, error: null }), 'needs-setup')
  assert.equal(tenantSetupState({
    environments: [{}],
    applications: [],
    loading: false,
    error: null,
  }), 'needs-setup')
  assert.equal(tenantSetupState({
    environments: [{}],
    applications: [{}],
    loading: false,
    error: null,
  }), 'ready')
})

test('workspace guards cover business pages without trapping topology administration', () => {
  assert.equal(isTenantWorkspacePath('/standards'), true)
  assert.equal(isTenantWorkspacePath('/standards/42'), true)
  assert.equal(isTenantWorkspacePath('/standards/42/'), true)
  assert.equal(isTenantWorkspacePath('/standardsx'), false)
  assert.equal(isTenantWorkspacePath('/environments'), false)
  assert.equal(isTenantWorkspacePath('/setup'), false)
})
