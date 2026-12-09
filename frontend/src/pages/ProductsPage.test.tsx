import type {} from '@testing-library/jest-dom/vitest'
import { act, fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { expect, it } from 'vitest'
import { AuthProvider } from '../auth/AuthContext'
import { ProductsPage } from './ProductsPage'
import { admin, apiUrl, deferred, product, reader, sessionHandler } from '../../test/fixtures'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'

function page(content = [product], pageNumber = 0, total = 25) {
  return { content, page: pageNumber, size: 10, totalElements: total,
    totalPages: Math.ceil(total / 10), first: pageNumber === 0, last: total <= (pageNumber + 1) * 10 }
}

function showList(account = admin) {
  server.use(sessionHandler(account), http.get(`${apiUrl}/products/stats`, () => HttpResponse.json([
    { category: 'Lighting', count: 1, averagePrice: 25 },
    { category: 'Audio', count: 1, averagePrice: 40 },
  ])))
  return renderWithProviders(<AuthProvider><ProductsPage /></AuthProvider>, '/products')
}

function captureList() {
  const requests: URLSearchParams[] = []
  server.use(http.get(`${apiUrl}/products`, ({ request }) => {
    const params = new URL(request.url).searchParams
    requests.push(params)
    return HttpResponse.json(page([product], Number(params.get('page'))))
  }))
  return requests
}

it('renders loading rows until the list arrives', async () => {
  const gate = deferred()
  server.use(http.get(`${apiUrl}/products`, async () => { await gate.promise; return HttpResponse.json(page()) }))
  showList()
  expect(within(screen.getByRole('table')).getAllByRole('row')).toHaveLength(6)
  expect(screen.queryByText(product.name)).not.toBeInTheDocument()
  await act(async () => gate.resolve())
  expect(await screen.findByText(product.name)).toBeInTheDocument()
})

it('renders an empty result without an error', async () => {
  server.use(http.get(`${apiUrl}/products`, () => HttpResponse.json(page([], 0, 0))))
  showList()
  expect(await screen.findByText('Nothing in this view yet')).toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

it('shows a ProblemDetail and reloads successfully after Retry', async () => {
  let calls = 0
  server.use(http.get(`${apiUrl}/products`, () => ++calls === 1
    ? HttpResponse.json({ status: 503, detail: 'Catalogue temporarily unavailable' }, { status: 503 })
    : HttpResponse.json(page())))
  showList()
  expect(await screen.findByRole('alert')).toHaveTextContent('Catalogue temporarily unavailable')
  await userEvent.setup().click(screen.getByRole('button', { name: 'Retry' }))
  expect(await screen.findByText(product.name)).toBeInTheDocument()
  expect(calls).toBe(2)
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

it('shows a safe fallback for a network failure', async () => {
  server.use(http.get(`${apiUrl}/products`, () => HttpResponse.error()))
  showList()
  expect(await screen.findByRole('alert')).toHaveTextContent('Check your connection and try again')
})

it('filters immediately on each search change, trims it and resets the page', async () => {
  const requests = captureList()
  showList()
  await screen.findByText(product.name)
  await userEvent.setup().click(screen.getByRole('button', { name: 'Go to next page' }))
  await waitFor(() => expect(requests.at(-1)?.get('page')).toBe('1'))
  const previous = requests.length
  fireEvent.change(screen.getByLabelText('Search products'), { target: { value: '  desk  ' } })
  await waitFor(() => expect(requests.at(-1)?.get('q')).toBe('desk'))
  expect(requests.length).toBeGreaterThan(previous)
  expect(requests.at(-1)?.get('page')).toBe('0')
})

it.each([reader, admin])('shows INR for partial and full search results as $username', async (account) => {
  const item = { ...product, name: 'boAt Airdopes 141', price: 1299 }
  const queries: string[] = []
  server.use(http.get(`${apiUrl}/products`, ({ request }) => {
    const query = new URL(request.url).searchParams.get('q')
    if (query) queries.push(query)
    const matches = query && item.name.toLowerCase().includes(query.toLowerCase())
    return HttpResponse.json(matches ? page([item], 0, 1) : page([], 0, 0))
  }))
  showList(account)
  await screen.findByText('Nothing in this view yet')
  const search = screen.getByLabelText('Search products')
  for (const query of ['AIRDO', item.name]) {
    fireEvent.change(search, { target: { value: query } })
    await waitFor(() => expect(queries.at(-1)).toBe(query))
    const row = await screen.findByRole('row', { name: /boAt Airdopes 141/ })
    expect(within(row).getByText('₹1,299.00')).toBeInTheDocument()
  }
})

it('sends page/sort/category/price parameters and clears filters', async () => {
  const requests = captureList()
  const user = userEvent.setup()
  showList()
  await screen.findByText(product.name)
  expect(requests[0].get('size')).toBe('10')
  expect(requests[0].get('sort')).toBe('createdAt,desc')
  await user.click(screen.getByRole('button', { name: 'Go to next page' }))
  await waitFor(() => expect(requests.at(-1)?.get('page')).toBe('1'))
  await user.click(screen.getByRole('button', { name: 'Product' }))
  await waitFor(() => expect(requests.at(-1)?.get('sort')).toBe('name,asc'))
  expect(requests.at(-1)?.get('page')).toBe('0')
  await user.click(within(screen.getByRole('columnheader', { name: /Product/ })).getByRole('button'))
  await waitFor(() => expect(requests.at(-1)?.get('sort')).toBe('name,desc'))
  await user.click(screen.getByRole('combobox', { name: 'Category' }))
  await user.click(await screen.findByRole('option', { name: 'Lighting' }))
  fireEvent.change(screen.getByLabelText('Min price'), { target: { value: '5' } })
  fireEvent.change(screen.getByLabelText('Max price'), { target: { value: '100' } })
  await waitFor(() => expect(requests.at(-1)?.get('maxPrice')).toBe('100'))
  expect(requests.at(-1)?.get('minPrice')).toBe('5')
  expect(requests.at(-1)?.get('category')).toBe('Lighting')
  await user.click(screen.getByRole('button', { name: 'Clear' }))
  await waitFor(() => expect(requests.at(-1)?.has('category')).toBe(false))
  expect(requests.at(-1)?.has('minPrice')).toBe(false)
  expect(requests.at(-1)?.has('maxPrice')).toBe(false)
})
