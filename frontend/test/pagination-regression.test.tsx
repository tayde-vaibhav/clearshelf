import type {} from '@testing-library/jest-dom/vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { expect, it } from 'vitest'
import { AuthProvider } from '../src/auth/AuthContext'
import { ProductsPage } from '../src/pages/ProductsPage'
import { admin, apiUrl, product, sessionHandler } from './fixtures'
import { renderWithProviders } from './render'
import { server } from './server'

it.each([['', false], ['', true], ['desk', true]] as const)(
  'preserves Next with applied search "%s"; whitespace edit: %s', async (appliedSearch, editWhitespace) => {
  const requests: Array<{ page: string | null; q: string | null }> = []
  server.use(
    sessionHandler(admin),
    http.get(`${apiUrl}/products/stats`, () => HttpResponse.json([])),
    http.get(`${apiUrl}/products`, ({ request }) => {
      const params = new URL(request.url).searchParams
      requests.push({ page: params.get('page'), q: params.get('q') })
      return HttpResponse.json({ content: [product], page: Number(params.get('page')),
        size: 10, totalElements: 25, totalPages: 3, first: params.get('page') === '0', last: false })
    }),
  )
  renderWithProviders(<AuthProvider><ProductsPage /></AuthProvider>, '/products')
  await screen.findByText(product.name)
  if (appliedSearch) {
    fireEvent.change(screen.getByLabelText('Search products'), { target: { value: appliedSearch } })
    await waitFor(() => expect(requests.at(-1)?.q).toBe(appliedSearch))
    await screen.findByText(product.name)
  }
  fireEvent.click(screen.getByRole('button', { name: 'Go to next page' }))
  await waitFor(() => expect(requests.at(-1)?.page).toBe('1'))
  if (editWhitespace) fireEvent.change(screen.getByLabelText('Search products'), { target: { value: ` ${appliedSearch} ` } })
  await waitFor(() => expect(requests.at(-1)?.page).toBe('1'))
  expect(requests).toEqual([
    { page: '0', q: null },
    ...(appliedSearch ? [{ page: '0', q: appliedSearch }] : []),
    { page: '1', q: appliedSearch || null },
  ])
  expect(screen.getByRole('button', { name: 'Go to previous page' })).toBeEnabled()
})
