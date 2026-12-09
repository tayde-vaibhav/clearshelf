import { setupServer } from 'msw/node'

// No passthrough handlers: every component-test request must be mocked.
export const server = setupServer()

// Counts only, never request details. An unexpected blocked frame fails the test
// even if the component catches MSW's synthetic error response.
export const networkGuard = { blocked: 0, expected: 0 }
