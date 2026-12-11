import type {} from '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import App from './App'
import { admin, apiUrl, catalogHandlers, deferred, product, reader, sessionHandler } from '../test/fixtures'
import { server } from '../test/server'

const clients = vi.hoisted(() => ({ active: [] as Array<{ clear: () => void }> }))

// Preserve the real query implementation and production route/auth components.
// Only disable retries/retention and retain a cleanup handle for App's private client.
vi.mock('@tanstack/react-query', async (importOriginal) => {
  const original = await importOriginal<typeof import('@tanstack/react-query')>()
  return {
    ...original,
    QueryClient: class extends original.QueryClient {
      constructor(options?: ConstructorParameters<typeof original.QueryClient>[0]) {
        super({ ...options, defaultOptions: {
          ...options?.defaultOptions,
          queries: { ...options?.defaultOptions?.queries, retry: false, gcTime: 0 },
        } })
        clients.active.push(this)
      }
    },
  }
})

afterEach(() => {
  cleanup()
  clients.active.forEach((client) => client.clear())
})

function showApp(path: string, isAdmin: boolean | null) {
  server.use(sessionHandler(isAdmin === null ? null : isAdmin ? admin : reader), ...catalogHandlers())
  window.history.replaceState(null, '', path)
  render(<App />)
}

it('redirects anonymous visitors away from protected products', async () => {
  showApp('/products', null)
  expect(await screen.findByRole('heading', { name: 'Sign in to Clearshelf' })).toBeInTheDocument()
  expect(window.location.pathname).toBe('/login')
  expect(screen.queryByRole('table', { name: 'Product catalogue' })).not.toBeInTheDocument()
})

it('hides all product write controls for a restored USER', async () => {
  const catalogueResponse = deferred()
  const onCatalogueResponse = ({ request }: { request: Request }) => {
    const { origin, pathname } = new URL(request.url)
    if (request.method === 'GET' && origin + pathname === `${apiUrl}/products`) catalogueResponse.resolve()
  }
  server.events.on('response:mocked', onCatalogueResponse)
  try {
    showApp('/products', false)
    // Synchronize with the real mocked catalogue response rather than spending
    // the DOM query's deadline on both session restoration and data fetching.
    await catalogueResponse.promise
    expect(await screen.findByText(product.name)).toBeInTheDocument()
  } finally {
    server.events.removeListener('response:mocked', onCatalogueResponse)
  }
  expect(screen.queryByRole('button', { name: 'Add product' })).not.toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Add product' })).not.toBeInTheDocument()
  expect(screen.queryByRole('link', { name: `Edit ${product.name}` })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: `Delete ${product.name}` })).not.toBeInTheDocument()
  expect(screen.queryByRole('columnheader', { name: 'Actions' })).not.toBeInTheDocument()
})

it.each(['/products/new', `/products/${product.id}/edit`])('blocks direct USER navigation to %s', async (path) => {
  showApp(path, false)
  expect(await screen.findByText(product.name)).toBeInTheDocument()
  await waitFor(() => expect(window.location.pathname).toBe('/products'))
  expect(screen.queryByRole('textbox', { name: /product name/i })).not.toBeInTheDocument()
})

it('shows create/edit/delete controls for ADMIN', async () => {
  showApp('/products', true)
  expect(await screen.findByText(product.name)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Add product' })).toBeEnabled()
  expect(screen.getByRole('link', { name: 'Add product' })).toHaveAttribute('href', '/products/new')
  expect(screen.getByRole('link', { name: `Edit ${product.name}` })).toHaveAttribute('href', `/products/${product.id}/edit`)
  expect(screen.getByRole('button', { name: `Delete ${product.name}` })).toBeEnabled()
})

it.each(['/products/new', `/products/${product.id}/edit`])('allows ADMIN navigation to %s', async (path) => {
  showApp(path, true)
  expect(await screen.findByRole('textbox', { name: /product name/i })).toBeInTheDocument()
  expect(window.location.pathname).toBe(path)
})
