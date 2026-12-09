import type {} from '@testing-library/jest-dom/vitest'
import { act, fireEvent, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { expect, it } from 'vitest'
import { ProductFormPage } from './ProductFormPage'
import { apiUrl, deferred, product } from '../../test/fixtures'
import { renderWithProviders } from '../../test/render'
import { observeCookieCredentials } from '../../test/requests'
import { server } from '../../test/server'

function field(label: RegExp, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } })
}

function showForm(editing = false, loadStatus = 200) {
  server.use(http.get(`${apiUrl}/products/${product.id}`, () => loadStatus === 200
    ? HttpResponse.json(product)
    : HttpResponse.json({ status: loadStatus, detail: 'Product not found' }, { status: loadStatus })))
  return renderWithProviders(<Routes>
    <Route path="/products/new" element={<ProductFormPage />} />
    <Route path="/products/:id/edit" element={<ProductFormPage />} />
    <Route path="/products" element={<h1>Saved catalogue</h1>} />
  </Routes>, editing ? `/products/${product.id}/edit` : '/products/new')
}

function validForm() {
  field(/^Product name/, '  qa-Desk lamp  ')
  field(/^Category/, '  Lighting  ')
  field(/^Price/, '25.50')
  field(/^Stock quantity/, '3')
  field(/^Description/, 'Synthetic description')
  field(/^Tags/, ' desk, lighting, ')
  field(/^Specifications/, '{"dimensions":{"width":12},"portable":true}')
}

function csrf() {
  server.use(http.get(`${apiUrl}/auth/csrf`, () => HttpResponse.json({ token: 'qa-csrf-fixture' })))
}

it('validates required fields without making an API write', async () => {
  showForm()
  await userEvent.setup().click(screen.getByRole('button', { name: 'Create product' }))
  expect(screen.getByLabelText(/^Product name/)).toHaveAccessibleDescription('Enter a product name.')
  expect(screen.getByLabelText(/^Category/)).toHaveAccessibleDescription('Enter a category.')
  expect(screen.getByLabelText(/^Price/)).toHaveAttribute('aria-invalid', 'true')
  // No write/CSRF handlers: an accidental request fails the network guard too.
})

const invalidValues: Array<[string, RegExp, string]> = [
  ['nonpositive price', /^Price/, '0'],
  ['overprecision price', /^Price/, '1.234'],
  ['oversized price', /^Price/, '1000000000000'],
  ['negative stock', /^Stock quantity/, '-1'],
  ['fractional stock', /^Stock quantity/, '1.5'],
  ['oversized stock', /^Stock quantity/, '2147483648'],
  ['oversized name', /^Product name/, 'x'.repeat(201)],
  ['oversized category', /^Category/, 'x'.repeat(101)],
  ['oversized description', /^Description/, 'x'.repeat(2001)],
  ['too many tags', /^Tags/, Array.from({ length: 21 }, (_, i) => `tag${i}`).join(',')],
  ['oversized tag', /^Tags/, 'x'.repeat(51)],
  ['malformed specs', /^Specifications/, '{'],
  ['array specs root', /^Specifications/, '[]'],
  ['null specs root', /^Specifications/, 'null'],
  ['operator-like key', /^Specifications/, '{"$ne":1}'],
  ['too many spec keys', /^Specifications/, JSON.stringify(Object.fromEntries(Array.from({ length: 31 }, (_, i) => [`key${i}`, i])))],
  ['excessive depth', /^Specifications/, '{"one":{"two":{"three":{"four":true}}}}'],
  ['oversized spec string', /^Specifications/, JSON.stringify({ text: 'x'.repeat(501) })],
  ['oversized spec array', /^Specifications/, JSON.stringify({ values: Array.from({ length: 51 }, () => 1) })],
  ['overprecision spec number', /^Specifications/, '{"number":1.1234567}'],
]

it.each(invalidValues)('rejects %s before sending any write', async (_title, label, value) => {
  showForm()
  validForm()
  // fireEvent intentionally bypasses browser maxLength to exercise JS validation.
  field(label, value)
  await userEvent.setup().click(screen.getByRole('button', { name: 'Create product' }))
  expect(screen.getByLabelText(label)).toHaveAttribute('aria-invalid', 'true')
  expect(screen.queryByText('Saved catalogue')).not.toBeInTheDocument()
})

it('posts only declared fields with CSRF/cookies and invalidates list/stat caches', async () => {
  csrf()
  const usesCookies = observeCookieCredentials('/products')
  let body: unknown
  let validCsrf = false
  server.use(http.post(`${apiUrl}/products`, async ({ request }) => {
    body = await request.json()
    validCsrf = request.headers.get('X-XSRF-TOKEN') === 'qa-csrf-fixture'
    return HttpResponse.json(product, { status: 201 })
  }))
  const { queryClient } = showForm()
  // Keep the deliberately seeded inactive entries until invalidation is checked.
  queryClient.setQueryDefaults(['products'], { gcTime: Infinity })
  queryClient.setQueryDefaults(['product-stats'], { gcTime: Infinity })
  queryClient.setQueryData(['products'], [])
  queryClient.setQueryData(['product-stats'], [])
  validForm()
  await userEvent.setup().click(screen.getByRole('button', { name: 'Create product' }))
  expect(await screen.findByRole('heading', { name: 'Saved catalogue' })).toBeInTheDocument()
  expect(body).toEqual({ name: 'qa-Desk lamp', category: 'Lighting', price: 25.5,
    description: 'Synthetic description', stock: 3, tags: ['desk', 'lighting'],
    specs: { dimensions: { width: 12 }, portable: true }, active: true })
  expect(validCsrf).toBe(true)
  expect(usesCookies()).toBe(true)
  expect(queryClient.getQueryState(['products'])?.isInvalidated).toBe(true)
  expect(queryClient.getQueryState(['product-stats'])?.isInvalidated).toBe(true)
})

it('shows server field errors accessibly and clears a field error when edited', async () => {
  csrf()
  server.use(http.post(`${apiUrl}/products`, () => HttpResponse.json({ status: 400,
    detail: 'Review product fields', errors: { name: 'Name rejected by server', price: 'Price rejected by server' },
  }, { status: 400 })))
  showForm()
  validForm()
  await userEvent.setup().click(screen.getByRole('button', { name: 'Create product' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Review product fields')
  expect(screen.getByLabelText(/^Product name/)).toHaveAccessibleDescription('Name rejected by server')
  expect(screen.getByLabelText(/^Price/)).toHaveAccessibleDescription('Price rejected by server')
  field(/^Product name/, 'qa-Corrected lamp')
  expect(screen.getByLabelText(/^Product name/)).not.toHaveAttribute('aria-invalid', 'true')
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  expect(screen.getByLabelText(/^Price/)).toHaveAccessibleDescription('Price rejected by server')
})

it('shows a controlled edit-load error', async () => {
  showForm(true, 404)
  expect(await screen.findByRole('alert')).toHaveTextContent('Product not found')
  expect(screen.queryByRole('button', { name: 'Save changes' })).not.toBeInTheDocument()
})

it('keeps edits visible on 409 and sends the loaded version without silent retry', async () => {
  csrf()
  const usesCookies = observeCookieCredentials(`/products/${product.id}`)
  let calls = 0
  let body: Record<string, unknown> = {}
  server.use(http.put(`${apiUrl}/products/${product.id}`, async ({ request }) => {
    calls += 1
    body = await request.json() as Record<string, unknown>
    return HttpResponse.json({ status: 409, detail: 'Product changed; reload before saving.' }, { status: 409 })
  }))
  showForm(true)
  await screen.findByRole('button', { name: 'Save changes' })
  field(/^Product name/, 'qa-Unsaved edit')
  await userEvent.setup().click(screen.getByRole('button', { name: 'Save changes' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Product changed; reload before saving.')
  expect(screen.getByLabelText(/^Product name/)).toHaveValue('qa-Unsaved edit')
  expect(body.version).toBe(product.version)
  expect(Object.keys(body).sort()).toEqual(['active', 'category', 'description', 'name', 'price', 'specs', 'stock', 'tags', 'version'])
  expect(usesCookies()).toBe(true)
  expect(calls).toBe(1)
  expect(screen.queryByText('Saved catalogue')).not.toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Save changes' })).toBeEnabled()
})

it('loads current values, sends a version-aware update and shows pending state', async () => {
  csrf()
  const gate = deferred()
  let body: Record<string, unknown> = {}
  let received = false
  server.use(http.put(`${apiUrl}/products/${product.id}`, async ({ request }) => {
    body = await request.json() as Record<string, unknown>
    received = true
    await gate.promise
    return HttpResponse.json({ ...product, name: body.name, version: product.version + 1 })
  }))
  showForm(true)
  await screen.findByRole('button', { name: 'Save changes' })
  expect(screen.getByLabelText(/^Product name/)).toHaveValue(product.name)
  field(/^Product name/, 'qa-Updated lamp')
  await userEvent.setup().click(screen.getByRole('button', { name: 'Save changes' }))
  await waitFor(() => expect(received).toBe(true))
  expect(screen.getByRole('button', { name: 'Saving…' })).toBeDisabled()
  expect(body.version).toBe(product.version)
  await act(async () => gate.resolve())
  expect(await screen.findByRole('heading', { name: 'Saved catalogue' })).toBeInTheDocument()
})

it('keeps the form and shows a safe message on a save network failure', async () => {
  csrf()
  server.use(http.post(`${apiUrl}/products`, () => HttpResponse.error()))
  showForm()
  validForm()
  await userEvent.setup().click(screen.getByRole('button', { name: 'Create product' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Unable to save this product')
  expect(screen.getByLabelText(/^Product name/)).toHaveValue('  qa-Desk lamp  ')
})
