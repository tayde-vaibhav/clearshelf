import '@testing-library/jest-dom/vitest'
import { cleanup, configure } from '@testing-library/react'
import { afterAll, afterEach, beforeAll, expect, vi } from 'vitest'
import { networkGuard, server } from './server'

// Failed queries must not serialize form values (including synthetic passwords).
configure({ getElementError: () => new Error('DOM query failed; DOM omitted to protect form values') })

beforeAll(() => server.listen({
  onUnhandledFrame() {
    // Fail closed without printing request bodies, headers or credentials.
    networkGuard.blocked += 1
    throw new Error('Unhandled component-test request blocked')
  },
}))

afterEach(() => {
  const { blocked, expected } = networkGuard
  networkGuard.blocked = 0
  networkGuard.expected = 0
  cleanup()
  server.resetHandlers()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  vi.unstubAllEnvs()
  vi.useRealTimers()
  window.history.replaceState(null, '', '/')
  window.localStorage.clear()
  window.sessionStorage.clear()
  expect(blocked, 'Unexpected unhandled network frames in component test').toBe(expected)
})

afterAll(() => server.close())
