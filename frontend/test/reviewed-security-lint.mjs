import { deepStrictEqual } from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { globSync, readFileSync, realpathSync } from 'node:fs'
import { relative } from 'node:path'
import { pathToFileURL } from 'node:url'
import { adjudicate } from './reviewed-security-policy.mjs'

const digest = bytes => createHash('sha256').update(bytes).digest('hex')

function integrityAnchors() {
  // Explicit inputs rather than paths supplied by the review manifest.
  const sources = [
    ['eslint.config.js', readFileSync('eslint.config.js')],
    ['eslint.security.config.js', readFileSync('eslint.security.config.js')],
    ['package-lock.json', readFileSync('package-lock.json')],
    ['playwright.config.ts', readFileSync('playwright.config.ts')],
    ['server/app.mjs', readFileSync('server/app.mjs')],
    ['server/start.mjs', readFileSync('server/start.mjs')],
    ['server/assets.mjs', readFileSync('server/assets.mjs')],
    ['server/assets.test.mjs', readFileSync('server/assets.test.mjs')],
    ['e2e/proxy-csrf-recovery.e2e.ts', readFileSync('e2e/proxy-csrf-recovery.e2e.ts')],
    ['e2e/support/4c4-diagnostics.mjs', readFileSync('e2e/support/4c4-diagnostics.mjs')],
    ['e2e/support/review-inputs.mjs', readFileSync('e2e/support/review-inputs.mjs')],
    ['e2e/support/review-inputs.test.mjs', readFileSync('e2e/support/review-inputs.test.mjs')],
    ['src/auth/AuthContext.tsx', readFileSync('src/auth/AuthContext.tsx')],
  ]
  const modules = [
    ['eslint', 'eslint/lib/api.js', readFileSync('node_modules/eslint/lib/api.js')],
    ['eslint-plugin-security', 'eslint-plugin-security/index.js', readFileSync('node_modules/eslint-plugin-security/index.js')],
    ['@eslint/js', '@eslint/js/src/index.js', readFileSync('node_modules/@eslint/js/src/index.js')],
    ['typescript-eslint', 'typescript-eslint/dist/index.js', readFileSync('node_modules/typescript-eslint/dist/index.js')],
    ['@typescript-eslint/parser', '@typescript-eslint/parser/dist/index.js', readFileSync('node_modules/@typescript-eslint/parser/dist/index.js')],
    ['eslint-plugin-react-hooks', 'eslint-plugin-react-hooks/index.js', readFileSync('node_modules/eslint-plugin-react-hooks/index.js')],
    ['eslint-plugin-react-refresh', 'eslint-plugin-react-refresh/index.js', readFileSync('node_modules/eslint-plugin-react-refresh/index.js')],
    ['globals', 'globals/index.js', readFileSync('node_modules/globals/index.js')],
    ['typescript', 'typescript/lib/typescript.js', readFileSync('node_modules/typescript/lib/typescript.js')],
  ]
  const moduleRoot = pathToFileURL(realpathSync('node_modules') + '/')
  for (const [name, entry, bytes] of modules) {
    if (import.meta.resolve(name) !== new URL(entry, moduleRoot).href) {
      throw new Error('unexpected resolved lint tool entry')
    }
    sources.push(['node_modules/' + entry, bytes])
  }
  sources.push(['node_modules/eslint-plugin-security/rules/detect-non-literal-fs-filename.js',
    readFileSync('node_modules/eslint-plugin-security/rules/detect-non-literal-fs-filename.js')])
  const [, authSource] = sources.find(([name]) => name === 'src/auth/AuthContext.tsx')
  if (authSource.toString('utf8').split('\n', 1).at(0)
    !== '/* eslint-disable react-refresh/only-export-components */') {
    throw new Error('reviewed nonsecurity directive changed')
  }
  return Object.fromEntries(sources.map(([name, bytes]) => [name, digest(bytes)]))
}

async function main() {
  const manifest = JSON.parse(readFileSync('test/reviewed-security-findings.json', 'utf8'))
  const before = integrityAnchors()
  deepStrictEqual(before, manifest.anchors, "reviewed integrity anchors changed")
  const { ESLint } = await import('eslint')
  const options = {
    overrideConfigFile: 'eslint.security.config.js',
    overrideConfig: { linterOptions: { reportUnusedDisableDirectives: 'warn', reportUnusedInlineConfigs: 'warn' } },
  }
  const eslint = new ESLint(options)
  const scope = []
  // Independent inventory; the patterns below reflect existing ESLint ignores.
  for (const file of globSync('**/*.{js,cjs,mjs,jsx,ts,tsx}', {
    exclude: ['**/node_modules', '**/.git', '**/dist', '**/coverage'],
  })) {
    if (!await eslint.isPathIgnored(file)) scope.push(file)
  }
  const raw = await eslint.lintFiles(['.'])
  const formatter = await eslint.loadFormatter('stylish')
  process.stdout.write(await formatter.format(raw))
  const counts = raw.reduce((total, file) => ({
    warnings: total.warnings + file.warningCount,
    errors: total.errors + file.errorCount,
    suppressed: total.suppressed + file.suppressedMessages.length,
  }), { warnings: 0, errors: 0, suppressed: 0 })
  console.log('Raw ESLint:', JSON.stringify(counts))
  const withoutInline = await new ESLint({ ...options, allowInlineConfig: false }).lintFiles(['.'])
  const normalize = results => results.map(result => ({ ...result, file: relative(process.cwd(), result.filePath) }))
  const after = integrityAnchors()
  if (JSON.stringify(before) !== JSON.stringify(after)) throw new Error('integrity anchors changed during lint')
  const result = adjudicate(manifest, after, scope, normalize(raw), normalize(withoutInline))
  const pass = result.unmatched.length === 0 && result.stale.length === 0
  console.log('Reviewed policy:', JSON.stringify({ ...result, exit: pass ? 0 : 1 }))
  process.exitCode = pass ? 0 : 1
}

try {
  await main()
} catch (error) {
  console.error('Reviewed policy failed:', error.message)
  process.exitCode = 1
}
