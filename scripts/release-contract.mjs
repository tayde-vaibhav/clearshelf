import { writeFileSync } from 'node:fs'
import { createHash } from 'node:crypto'
import { pathToFileURL } from 'node:url'

const repository = 'tayde-vaibhav/clearshelf'
const workflow = '.github/workflows/publish-release.yml'
const ref = 'refs/heads/main'
const commitPattern = /^[a-f0-9]{40}$/
const hashPattern = /^[a-f0-9]{64}$/
const digestPattern = /^sha256:[a-f0-9]{64}$/

function requireValid(condition, message) {
  if (!condition) throw new Error(message)
}

function parse(bytes) {
  requireValid(bytes.length <= 8192, 'JSON exceeds 8192 bytes')
  const json = new TextDecoder('utf-8', { fatal: true, ignoreBOM: true }).decode(bytes)
  const value = JSON.parse(json)
  // Both closed schemas have globally unique member names, including nested members.
  const keys = new Set()
  for (const match of json.matchAll(/("(?:[^"\\]|\\[\s\S])*")(\s*:)?|(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)/g)) {
    if (match[2]) {
      const key = JSON.parse(match[1])
      requireValid(!keys.has(key), 'Duplicate JSON member')
      keys.add(key)
    }
    if (match[3]) requireValid(/^(0|[1-9]\d*)$/.test(match[3]), 'Expected lexical unsigned integer')
  }
  return value
}

function fields(value, expected) {
  requireValid(value && typeof value === 'object' && !Array.isArray(value)
    && Object.keys(value).length === expected.length && expected.every(key => Object.hasOwn(value, key)),
  'Unexpected JSON fields')
}

export function validateManifest(bytes) {
  const value = parse(bytes)
  fields(value, ['schema_version', 'git_commit', 'platform', 'images'])
  fields(value.images, ['backend', 'frontend'])
  requireValid(value.schema_version === 1 && typeof value.git_commit === 'string'
    && commitPattern.test(value.git_commit) && value.platform === 'linux/arm64', 'Invalid manifest identity')
  for (const component of ['backend', 'frontend']) {
    const prefix = `ghcr.io/${repository}-${component}@`
    const image = value.images[component]
    requireValid(typeof image === 'string' && image.startsWith(prefix)
      && digestPattern.test(image.slice(prefix.length)), 'Invalid image reference')
  }
  return value
}

function timestamp(value) {
  requireValid(typeof value === 'string' && /^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ$/.test(value), 'Invalid timestamp')
  const ms = Date.parse(value)
  requireValid(Number.isFinite(ms) && new Date(ms).toISOString() === value.replace('Z', '.000Z'), 'Invalid timestamp')
  return ms
}

// Fixture/reference validation only. Track B owns signature and durable replay verification.
export function validateAuthorization(bytes, manifest, { releaseId, highestSequence, now }) {
  const value = parse(bytes)
  fields(value, ['schema_version', 'repository', 'target', 'release_id', 'manifest_sha256',
    'git_commit', 'workflow', 'ref', 'sequence', 'issued_at', 'expires_at'])
  const approved = validateManifest(manifest)
  requireValid(value.schema_version === 1 && value.repository === repository && value.target === 'clearshelf-production'
    && value.workflow === workflow && value.ref === ref && value.git_commit === approved.git_commit, 'Invalid authorization binding')
  requireValid(Number.isSafeInteger(value.release_id) && value.release_id > 0 && value.release_id === releaseId
    && Number.isSafeInteger(value.sequence) && value.sequence > 0 && value.sequence > highestSequence, 'Invalid release ID or sequence')
  requireValid(typeof value.manifest_sha256 === 'string' && hashPattern.test(value.manifest_sha256)
    && value.manifest_sha256 === createHash('sha256').update(manifest).digest('hex'), 'Invalid manifest hash')
  const issued = timestamp(value.issued_at)
  const expires = timestamp(value.expires_at)
  requireValid(Number.isFinite(now) && issued <= now + 60_000 && expires > now
    && expires > issued && expires - issued <= 86_400_000, 'Invalid authorization time window')
  return value
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const [commit, backend, frontend] = process.argv.slice(2)
  const bytes = Buffer.from(JSON.stringify({
    schema_version: 1, git_commit: commit, platform: 'linux/arm64',
    images: { backend: `ghcr.io/${repository}-backend@${backend}`, frontend: `ghcr.io/${repository}-frontend@${frontend}` },
  }) + '\n')
  validateManifest(bytes)
  writeFileSync('release-manifest.json', bytes, { flag: 'wx' })
}
