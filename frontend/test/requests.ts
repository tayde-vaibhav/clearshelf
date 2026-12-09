import { vi } from 'vitest'

/** Observe only a boolean at the real fetch boundary; never retain/log bodies. */
export function observeCookieCredentials(path: string) {
  let included = false
  const interceptedFetch = globalThis.fetch
  vi.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
    if (String(input).endsWith(path)) included = init?.credentials === 'include'
    return interceptedFetch(input, init)
  })
  return () => included
}
