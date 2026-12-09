import { useQuery } from '@tanstack/react-query'
import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, it } from 'vitest'
import { renderWithProviders } from './render'
import { networkGuard, server } from './server'

const endpoint = 'http://localhost:5173/__qa__/setup'

function SetupProbe() {
  const query = useQuery({
    queryKey: ['setup-smoke'],
    queryFn: async () => {
      const response = await fetch(endpoint)
      if (!response.ok) throw new Error('Setup request failed')
      return response.text()
    },
  })
  return <button onClick={() => { void query.refetch() }}>{query.data ?? 'Loading setup'}</button>
}

it('renders in the DOM and intercepts requests without a running API', async () => {
  let requests = 0
  server.use(http.get(endpoint, () => {
    requests += 1
    return HttpResponse.text('Mocked setup ready')
  }))
  const { queryClient } = renderWithProviders(<SetupProbe />)
  const button = await screen.findByRole('button', { name: 'Mocked setup ready' })
  expect(button).toBeInTheDocument()
  expect(requests).toBe(1)
  await userEvent.setup().click(button)
  expect(requests).toBe(2)
  queryClient.clear()
})

it('starts with no handlers leaked from the preceding test', () => {
  expect(server.listHandlers()).toHaveLength(0)
})

it('blocks unhandled requests rather than contacting an application', async () => {
  // Only this deliberate guard probe permits one blocked frame. All other
  // component cases fail in afterEach if an unhandled request was swallowed.
  networkGuard.expected = 1
  const response = await fetch(endpoint)
  expect(response.status).toBe(500)
  expect(await response.text()).toContain('Unhandled component-test request blocked')
  expect(networkGuard.blocked).toBe(1)
})
