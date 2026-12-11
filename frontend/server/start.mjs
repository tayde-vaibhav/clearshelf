import { createServer } from 'node:http'
import { createServer as createTlsServer } from 'node:https'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { loadBuild } from './assets.mjs'
import { createFrontendHandler } from './app.mjs'
import { BASE_HEADERS } from './policy.mjs'

try {
  const host = process.env.FRONTEND_HOST || 'localhost'
  const value = process.env.FRONTEND_PORT || '5173'
  if (!/^\d{1,5}$/.test(value) || Number(value) < 1 || Number(value) > 65535) throw new Error()
  const build = loadBuild(fileURLToPath(new URL('../dist/', import.meta.url)))
  const publicOrigin = process.env.CLEARSHELF_PUBLIC_ORIGIN
  const webProxyToken = process.env.CLEARSHELF_WEB_PROXY_TOKEN
  if (publicOrigin && (!/^https:\/\/[a-z0-9.-]+$/.test(publicOrigin) || !/^[a-f0-9]{64}$/.test(webProxyToken ?? '')
    || !build.template.includes('/clearshelf/assets/'))) throw new Error()
  const handler = createFrontendHandler({ ...build, apiTarget: process.env.FRONTEND_API_PROXY_TARGET, publicOrigin, webProxyToken })
  const listener = (request, response) => {
    handler(request, response).catch(() => {
      if (!response.headersSent) response.writeHead(500, { ...BASE_HEADERS, 'content-type': 'application/problem+json' })
      response.end('{"type":"about:blank","title":"Request failed","status":500}')
    })
  }
  const options = { maxHeaderSize: 16_384 }
  const tlsDir = '/run/clearshelf-tls'
  const server = publicOrigin ? createTlsServer({
    ...options,
    key: readFileSync(join(tlsDir, 'server.key')),
    cert: readFileSync(join(tlsDir, 'server.crt')),
    ca: readFileSync(join(tlsDir, 'edge-ca.crt')),
    requestCert: true,
    rejectUnauthorized: true,
    minVersion: 'TLSv1.2',
  }, listener) : createServer(options, listener)
  server.requestTimeout = 15_000
  server.headersTimeout = 10_000
  server.keepAliveTimeout = 5_000
  server.maxRequestsPerSocket = 100
  server.on('error', () => { console.error('Frontend server startup failed'); process.exitCode = 1 })
  server.listen(Number(value), host, () => {
    if (publicOrigin) {
      const health = createServer((request, response) => {
        response.writeHead(request.url === '/health' ? 200 : 404).end()
      })
      health.on('error', () => { server.close(); process.exitCode = 1 })
      health.listen(3001, '127.0.0.1')
    }
    console.info('Frontend HTML server ready')
  })
} catch {
  // No config values, filesystem paths, request bodies or underlying errors in logs.
  console.error('Frontend server startup failed; check build and server configuration')
  process.exitCode = 1
}
