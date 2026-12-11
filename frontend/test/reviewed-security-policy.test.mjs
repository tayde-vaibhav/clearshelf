import assert from 'node:assert/strict'
import { test } from 'node:test'
import manifest from './reviewed-security-findings.json' with { type: 'json' }
import { adjudicate } from './reviewed-security-policy.mjs'

function fixture() {
  const approved = structuredClone(manifest)
  const scope = [...new Set(approved.findings.map(finding => finding.file)), 'clean.mjs']
  approved.requiredScope = scope.slice()
  const raw = scope.map(file => {
    const findings = approved.findings.filter(finding => finding.file === file)
    const messages = findings.filter(finding => finding.kind === 'warning').map(finding => structuredClone(finding.diagnostic))
    const suppressedMessages = findings.filter(finding => finding.kind === 'suppressed')
      .map(finding => structuredClone(finding.diagnostic))
    return { file, messages, suppressedMessages, warningCount: messages.length, errorCount: 0, fatalErrorCount: 0 }
  })
  const control = raw.map(row => ({
    ...row,
    messages: [...row.messages, ...row.suppressedMessages].map(message => structuredClone(message)),
    errorCount: row.suppressedMessages.length,
    suppressedMessages: [],
  }))
  return { approved, anchors: structuredClone(approved.anchors), scope, raw, control }
}

const evaluate = ({ approved, anchors, scope, raw, control }) => adjudicate(approved, anchors, scope, raw, control)

test('accepts exactly the 37 security warnings and the supplemental directive', () => {
  const result = evaluate(fixture())
  assert.equal(result.accepted.length, 38)
  assert.ok(result.accepted.includes('A3-REFRESH'))
  assert.deepEqual(result.unmatched, [])
  assert.deepEqual(result.stale, [])
})

for (const [name, change] of [
  ['changed message', message => { message.message += ' changed' }],
  ['moved warning', message => { message.line += 1 }],
  ['changed severity', message => { message.severity = 2 }],
  ['unapproved rule', message => { message.ruleId = 'security/other' }],
]) {
  test('rejects ' + name, () => {
    const input = fixture()
    for (const report of [input.raw, input.control]) {
      const row = report.find(result => result.warningCount)
      change(row.messages.at(0))
      row.errorCount = row.messages.filter(message => message.severity === 2).length
      row.warningCount = row.messages.length - row.errorCount
    }
    const result = evaluate(input)
    assert.equal(result.unmatched.length, 1)
    assert.deepEqual(result.stale, ['A3-01'])
  })
}

test('rejects a copied finding at another file even if everything approved is present', () => {
  const input = fixture()
  for (const report of [input.raw, input.control]) {
    const site = report.find(row => row.warningCount)
    const other = report.find(row => row.file === 'clean.mjs')
    other.messages.push(site.messages.at(0))
    other.warningCount += 1
  }
  assert.equal(evaluate(input).unmatched.length, 1)
})

test('fails an approval that is no longer emitted', () => {
  const input = fixture()
  for (const report of [input.raw, input.control]) {
    const row = report.find(result => result.warningCount)
    row.messages.shift()
    row.warningCount -= 1
  }
  assert.deepEqual(evaluate(input).stale, ['A3-01'])
})

for (const name of ['server/assets.mjs', 'src/auth/AuthContext.tsx', 'eslint.security.config.js',
  'package-lock.json', 'node_modules/eslint/lib/api.js', 'playwright.config.ts']) {
  test('rejects hash drift: ' + name, () => {
    const input = fixture()
    input.anchors = { ...input.anchors, [name]: 'changed' }
    assert.throws(() => evaluate(input), /integrity anchor mismatch/)
  })
}

test('rejects hidden security findings and detects inline configurations that erase warnings', () => {
  const input = fixture()
  const row = input.raw.find(result => result.warningCount)
  const message = row.messages.shift()
  row.warningCount -= 1
  assert.throws(() => evaluate(input), /inline configuration/)
  row.suppressedMessages.push(message)
  assert.throws(() => evaluate(input), /unapproved suppression/)
})

test('rejects an extended or additional nonsecurity suppression', () => {
  const input = fixture()
  const row = input.raw.find(result => result.suppressedMessages.length)
  row.suppressedMessages.at(0).suppressions.push({ kind: 'directive', justification: 'another directive' })
  assert.throws(() => evaluate(input), /unapproved suppression/)
})

for (const [name, change, error] of [
  ['duplicate approval', input => { input.approved.findings.splice(0, 1, input.approved.findings.at(1)) }, /duplicate approval/],
  ['clean source missing before tool invocation', input => { input.scope.pop(); input.raw.pop(); input.control.pop() }, /reviewed scan scope missing/],
  ['missing report', input => { input.raw = undefined }, /scan scope mismatch/],
  ['clean scope omission', input => { input.raw.pop() }, /scan scope mismatch/],
  ['duplicated scan row', input => { input.raw.splice(-1, 1, input.raw.at(0)) }, /incomplete scan scope/],
  ['malformed report', input => { input.raw.at(0).messages = null }, /invalid scan result/],
  ['fatal lint failure', input => { input.raw.at(0).fatalErrorCount = 1 }, /invalid scan result/],
  ['unreported count mismatch', input => { input.raw.at(0).warningCount += 1 }, /invalid scan result/],
]) {
  test('fails closed: ' + name, () => {
    const input = fixture()
    change(input)
    assert.throws(() => evaluate(input), error)
  })
}
