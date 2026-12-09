import { http, HttpResponse } from 'msw'
import type { AuthUser, Product } from '../src/api/client'

export const apiUrl = 'http://localhost:5173/api/v1'
export const admin: AuthUser = { username: 'qa-admin', roles: ['ADMIN'] }
export const reader: AuthUser = { username: 'qa-user', roles: ['USER'] }
export const product: Product = {
  id: 'qa-product', name: 'qa-Desk lamp', description: 'Synthetic component fixture',
  category: 'Lighting', price: 25, stock: 3, tags: [], specs: {}, active: true,
  version: 2, createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z',
}

export function sessionHandler(user: AuthUser | null) {
  return http.get(`${apiUrl}/auth/me`, () => user
    ? HttpResponse.json(user)
    : HttpResponse.json({ status: 401, detail: 'Sign in required' }, { status: 401 }))
}

export function catalogHandlers() {
  return [
    http.get(`${apiUrl}/products`, () => HttpResponse.json({
      content: [product], page: 0, size: 10, totalElements: 1, totalPages: 1,
      first: true, last: true,
    })),
    http.get(`${apiUrl}/products/stats`, () => HttpResponse.json([])),
    http.get(`${apiUrl}/products/${product.id}`, () => HttpResponse.json(product)),
  ]
}

export function deferred() {
  let resolve!: () => void
  const promise = new Promise<void>((done) => { resolve = done })
  return { promise, resolve }
}
