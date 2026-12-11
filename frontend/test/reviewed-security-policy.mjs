const filesystemRule = 'security/detect-non-literal-fs-filename'
const refreshRule = 'react-refresh/only-export-components'

function diagnosticKey(file, message) {
  const { ruleId, severity, line, column, endLine, endColumn, messageId } = message
  if (typeof ruleId !== 'string' || ![1, 2].includes(severity)
    || ![line, column, endLine, endColumn].every(value => Number.isInteger(value) && value > 0)
    || typeof message.message !== 'string'
    || (messageId != null && typeof messageId !== 'string')) throw new Error('invalid diagnostic')
  return JSON.stringify([file, ruleId, severity, line, column, endLine, endColumn, messageId ?? null, message.message])
}

export function adjudicate(manifest, anchors, scope, raw, withoutInline) {
  const pins = new Map(Object.entries(manifest.anchors))
  if (manifest.version !== 1 || !Array.isArray(manifest.findings)
    || manifest.findings.length !== 38 || pins.size !== Object.keys(anchors).length
    || Object.entries(anchors).some(([name, value]) => pins.get(name) !== value)) {
    throw new Error('review manifest or integrity anchor mismatch')
  }
  const expected = new Map()
  const ids = new Set()
  for (const { id, file, kind, diagnostic } of manifest.findings) {
    const fs = kind === 'warning' && /^A3-(0[1-9]|[12][0-9]|3[0-7])$/.test(id)
      && diagnostic.ruleId === filesystemRule && diagnostic.severity === 1
    const refresh = kind === 'suppressed' && id === 'A3-REFRESH'
      && file === 'src/auth/AuthContext.tsx' && diagnostic.ruleId === refreshRule && diagnostic.severity === 2
    const key = diagnosticKey(file, diagnostic)
    if ((!fs && !refresh) || !pins.has(file) || ids.has(id) || expected.has(key)) {
      throw new Error('invalid or duplicate approval')
    }
    ids.add(id)
    expected.set(key, { id, kind })
  }

  if (!Array.isArray(scope) || !scope.length) throw new Error('invalid scan scope')
  const files = new Set(scope)
  if (files.size !== scope.length) throw new Error('duplicate scan scope path')
  const required = manifest.requiredScope
  if (!Array.isArray(required) || !required.length || new Set(required).size !== required.length
    || required.some(file => typeof file !== 'string' || !file)) throw new Error('invalid reviewed scan scope')
  const missing = required.filter(file => !files.has(file))
  if (missing.length) throw new Error('reviewed scan scope missing: ' + missing.join(', '))
  function collect(report, inline) {
    if (!Array.isArray(report) || report.length !== files.size) throw new Error('scan scope mismatch')
    const results = new Map()
    const seen = new Set()
    for (const { file, messages, suppressedMessages, errorCount, warningCount, fatalErrorCount } of report) {
      if (!files.has(file) || seen.has(file) || !Array.isArray(messages) || !Array.isArray(suppressedMessages)
        || fatalErrorCount !== 0 || errorCount !== messages.filter(m => m.severity === 2).length
        || warningCount !== messages.filter(m => m.severity === 1).length
        || (!inline && suppressedMessages.length)) throw new Error('invalid scan result or incomplete scan scope')
      seen.add(file)
      for (const [kind, diagnostics] of [['warning', messages], ['suppressed', suppressedMessages]]) {
        for (const diagnostic of diagnostics) {
          const key = diagnosticKey(file, diagnostic)
          if (diagnostic.fatal || results.has(key)) throw new Error('fatal or duplicate diagnostic')
          if (kind === 'suppressed' && (diagnostic.ruleId !== refreshRule
            || JSON.stringify(diagnostic.suppressions) !== '[{"kind":"directive","justification":""}]')) {
            throw new Error('unapproved suppression')
          }
          results.set(key, kind)
        }
      }
    }
    return results
  }

  const actual = collect(raw, true)
  const control = collect(withoutInline, false)
  if (actual.size !== control.size || [...actual.keys()].some(key => !control.has(key))) {
    throw new Error('diagnostics change when inline configuration is disabled')
  }
  const accepted = new Set()
  const unmatched = []
  for (const [key, kind] of actual) {
    const approval = expected.get(key)
    if (approval?.kind === kind) accepted.add(approval.id)
    else unmatched.push(key)
  }
  const stale = [...expected.values()].map(({ id }) => id).filter(id => !accepted.has(id))
  return { accepted: [...accepted].sort(), unmatched, stale }
}
