import test from 'node:test'
import assert from 'node:assert/strict'
import { createHash, generateKeyPairSync, sign, verify } from 'node:crypto'
import { validateAuthorization, validateManifest } from './release-contract.mjs'

const json = object => Buffer.from(JSON.stringify(object))
const commit = 'a'.repeat(40)
const manifest = json({
  schema_version: 1, git_commit: commit, platform: 'linux/arm64',
  images: {
    backend: 'ghcr.io/tayde-vaibhav/clearshelf-backend@sha256:' + 'b'.repeat(64),
    frontend: 'ghcr.io/tayde-vaibhav/clearshelf-frontend@sha256:' + 'c'.repeat(64),
  },
})
const envelope = {
  schema_version: 1, repository: 'tayde-vaibhav/clearshelf', target: 'clearshelf-production',
  release_id: 42, manifest_sha256: createHash('sha256').update(manifest).digest('hex'),
  git_commit: commit, workflow: '.github/workflows/publish-release.yml', ref: 'refs/heads/main',
  sequence: 8, issued_at: '2026-12-11T00:00:00Z', expires_at: '2026-12-12T00:00:00Z',
}
const policy = { releaseId: 42, highestSequence: 7, now: Date.parse('2026-12-11T00:00:00Z') }
const validate = (body, payload = manifest, overrides = {}) =>
  validateAuthorization(body, payload, { ...policy, ...overrides })

test('accept exact manifest and bound envelope; permit JSON whitespace and order', () => {
  assert.equal(validateManifest(manifest).git_commit, commit)
  const reordered = Buffer.from(JSON.stringify(Object.fromEntries(Object.entries(envelope).reverse()), null, 2))
  assert.deepEqual(validate(reordered), envelope)
})

test('reject manifest duplicates, unknown fields, oversized/invalid UTF-8 and mutable images', () => {
  const text = manifest.toString()
  for (const bad of [
    Buffer.from(text.replace('"backend":', '"backend":null,"back\\u0065nd":')),
    Buffer.from(text.replace('"platform":', '"extra":0,"platform":')),
    Buffer.from(text.replace('linux/arm64', 'linux/amd64')),
    Buffer.from(text.replace(/@sha256:b+/, ':latest')),
    Buffer.concat([manifest, Buffer.alloc(8192, 32)]),
    Buffer.from([0xff]),
  ]) assert.throws(() => validateManifest(bad))
})

test('reject authorization binding, hash and schema failures', () => {
  for (const mutation of [
    { repository: 'someone/else' }, { workflow: 'other.yml' }, { git_commit: 'b'.repeat(40) },
    { ref: 'refs/heads/topic' }, { target: 'staging' }, { release_id: 43 }, { extra: true },
    { manifest_sha256: '0'.repeat(64) }, { schema_version: true }, { sequence: 0 },
    { sequence: Number.MAX_SAFE_INTEGER + 1 }, { expires_at: '2026-02-30T00:00:00Z' },
  ]) assert.throws(() => validate(json({ ...envelope, ...mutation })))
  assert.throws(() => validate(json(envelope), Buffer.concat([manifest, Buffer.from('\n')])))
  for (const value of ['42.0', '42e0', '042', '-0', '42,"release_id":42']) {
    assert.throws(() => validate(Buffer.from(json(envelope).toString().replace('"release_id":42', '"release_id":' + value))))
  }
})

test('enforce sequence, exclusive expiry, lifetime and future skew', () => {
  assert.throws(() => validate(json(envelope), manifest, { highestSequence: 8 }))
  assert.throws(() => validate(json(envelope), manifest, { now: Date.parse(envelope.expires_at) }))
  assert.throws(() => validate(json({ ...envelope, expires_at: '2026-12-12T00:00:01Z' })))
  assert.doesNotThrow(() => validate(json(envelope), manifest, { now: policy.now - 60_000 }))
  assert.throws(() => validate(json(envelope), manifest, { now: policy.now - 60_001 }))
})

test('synthetic Ed25519 signature binds exact bytes with 64-byte detached output', () => {
  const { privateKey, publicKey } = generateKeyPairSync('ed25519')
  const bytes = json(envelope)
  const signed = sign(null, bytes, privateKey)
  assert.equal(signed.length, 64)
  assert.equal(verify(null, bytes, publicKey, signed), true)
  assert.equal(verify(null, Buffer.concat([bytes, Buffer.from('\n')]), publicKey, signed), false)
  assert.equal(verify(null, bytes, generateKeyPairSync('ed25519').publicKey, signed), false)
})
