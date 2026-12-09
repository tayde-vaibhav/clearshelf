import type { Page, Response } from '@playwright/test'
import type { CategoryStats, ProductPage } from '../src/api/client'
import { test, expect } from './support/uat-fixtures'
import { QaFailure, UI_ORIGIN } from './support/qa-api'

function listResponse(page: Page, matches: (query: URLSearchParams) => boolean) {
  return page.waitForResponse(response => {
    const url = new URL(response.url())
    return url.origin === UI_ORIGIN && url.pathname === '/api/v1/products'
      && response.request().method() === 'GET' && matches(url.searchParams)
  })
}

async function productPage(response: Response): Promise<ProductPage> {
  expect(response.status()).toBe(200)
  return await response.json() as ProductPage
}

async function firstProduct(page: Page) {
  return page.evaluate(async () => {
    const response = await fetch('/api/v1/products?page=0&size=10', { credentials: 'include' })
    const body = await response.json()
    return { status: response.status, body }
  }) as Promise<{ status: number; body: ProductPage }>
}

test('@uat U1.user-session-reload-logout-and-back', async ({ user }) => {
  await user.getByRole('link', { name: 'Products', exact: true }).click()
  await expect(user).toHaveURL(`${UI_ORIGIN}/products`)
  await expect(user.getByRole('table', { name: 'Product catalogue', exact: true })).toBeVisible()
  await user.reload()
  await expect(user.getByRole('table', { name: 'Product catalogue', exact: true })).toBeVisible()

  await user.getByRole('button', { name: 'Account menu for user', exact: true }).click()
  await user.getByRole('menuitem', { name: 'Sign out', exact: true }).click()
  await expect(user).toHaveURL(`${UI_ORIGIN}/login`)
  await user.goBack()
  await expect(user).toHaveURL(`${UI_ORIGIN}/login`)
  await expect(user.getByRole('table', { name: 'Product catalogue', exact: true })).toHaveCount(0)
})

test('@uat U2.user-browse-pagination-sort-search-and-filters', async ({ user }) => {
  await user.goto('/products')
  const initialResponse = await firstProduct(user)
  expect(initialResponse.status).toBe(200)
  const initial = initialResponse.body
  expect(initial.totalElements).toBe(500)
  expect(initial.content).toHaveLength(10)

  const next = listResponse(user, query => query.get('page') === '1')
  await user.getByRole('button', { name: 'Go to next page', exact: true }).click()
  expect((await productPage(await next)).page).toBe(1)
  await expect(user.getByText('11–20 of 500', { exact: true })).toBeVisible()

  const sorted = listResponse(user, query => query.get('sort') === 'price,asc')
  await user.getByRole('columnheader', { name: /^Price/ }).getByRole('button').click()
  const sortedPage = await productPage(await sorted)
  expect(sortedPage.content.every((product, index, products) => index === 0
    || products[index - 1].price <= product.price)).toBe(true)

  const term = initial.content[0]?.name.match(/[A-Za-z]{4,}/)?.[0]
  if (!term) throw new QaFailure('QA_UNEXPECTED_RESPONSE')
  const searchQueries: string[] = []
  user.on('request', request => {
    const url = new URL(request.url())
    if (url.pathname === '/api/v1/products' && url.searchParams.has('q')) {
      searchQueries.push(url.searchParams.get('q') ?? '')
    }
  })
  const search = user.getByRole('textbox', { name: 'Search products', exact: true })
  const partialTerm = term.slice(0, -1)
  const partialSearch = listResponse(user, query => query.get('q') === partialTerm)
  await search.fill(partialTerm)
  await productPage(await partialSearch)
  const fullSearch = listResponse(user, query => query.get('q') === term)
  await search.fill(term)
  const searchPage = await productPage(await fullSearch)
  expect(searchQueries).toEqual([partialTerm, term])
  expect(searchPage.page).toBe(0)
  expect(searchPage.totalElements).toBeGreaterThan(0)
  await expect(user.getByText(`1–${searchPage.content.length} of ${searchPage.totalElements}`, { exact: true }))
    .toBeVisible()

  await user.getByRole('button', { name: 'Clear', exact: true }).click()
  const sample = initial.content[0]
  if (!sample) throw new QaFailure('QA_UNEXPECTED_RESPONSE')
  const category = listResponse(user, query => query.get('category') === sample.category)
  await user.getByRole('combobox', { name: 'Category', exact: true }).click()
  await user.getByRole('option', { name: sample.category, exact: true }).click()
  const byCategory = await productPage(await category)
  expect(byCategory.content.every(product => product.category === sample.category)).toBe(true)
  const lower = Math.floor(sample.price)
  const upper = Math.ceil(sample.price) + 1
  const filtered = listResponse(user, query => query.get('category') === sample.category
    && query.get('minPrice') === String(lower) && query.get('maxPrice') === String(upper))
  await user.getByRole('spinbutton', { name: 'Min price', exact: true }).fill(String(lower))
  await user.getByRole('spinbutton', { name: 'Max price', exact: true }).fill(String(upper))
  const byPrice = await productPage(await filtered)
  expect(byPrice.content.every(product => product.category === sample.category
    && product.price >= lower && product.price <= upper)).toBe(true)

  await user.getByRole('button', { name: 'Clear', exact: true }).click()
  const empty = listResponse(user, query => query.get('q') === 'qa-uat-no-such-product')
  await search.fill('qa-uat-no-such-product')
  expect((await productPage(await empty)).totalElements).toBe(0)
  await expect(user.getByText('Nothing in this view yet', { exact: true })).toBeVisible()
})

test('@uat U3.user-dashboard-matches-stats-api', async ({ user }) => {
  const statsResponse = user.waitForResponse(response => new URL(response.url()).pathname === '/api/v1/products/stats'
    && response.request().method() === 'GET')
  await user.reload()
  await expect(user).toHaveURL(`${UI_ORIGIN}/dashboard`)
  const response = await statsResponse
  expect(response.status()).toBe(200)
  const stats = await response.json() as CategoryStats[]
  expect(stats.length).toBeGreaterThan(0)
  expect(stats.reduce((sum, item) => sum + item.count, 0)).toBe(500)
  await expect(user.locator('.metric-value').first()).toHaveText('500')
  await expect(user.getByRole('img', { name: 'Bar chart showing product counts by category' })).toBeVisible()
  await expect(user.getByRole('img', { name: 'Bar chart showing average prices by category' })).toBeVisible()
})

test('@uat U4.user-has-no-write-actions-or-routes', async ({ user }) => {
  await user.goto('/products')
  await expect(user.getByRole('table', { name: 'Product catalogue', exact: true })).toBeVisible()
  const writeAction = /^(?:Add product$|Create product$|Edit(?:\s|$)|Delete(?:\s|$)|Remove product$)/
  await expect(user.getByRole('button', { name: writeAction, includeHidden: true })).toHaveCount(0)
  await expect(user.getByRole('link', { name: writeAction, includeHidden: true })).toHaveCount(0)
  for (const path of ['/products/new', '/products/does-not-matter/edit']) {
    await user.goto(path)
    await expect(user).toHaveURL(`${UI_ORIGIN}/products`)
  }
})

test('@uat U5.expired-user-session-shows-message', async ({ user }) => {
  const productsLink = user.getByRole('link', { name: 'Products', exact: true })
  await expect(productsLink).toBeVisible()
  await expect(user.locator('.metric-value').first()).toHaveText('500')
  await user.context().clearCookies({ name: 'ACCESS_TOKEN' })
  const unauthorized = user.waitForResponse(response => {
    const url = new URL(response.url())
    return url.origin === UI_ORIGIN && url.pathname === '/api/v1/products'
      && response.request().method() === 'GET' && response.status() === 401
  }, { timeout: 5_000 })
  await productsLink.click()
  await unauthorized
  await expect(user).toHaveURL(`${UI_ORIGIN}/login`)
  await expect(user.getByRole('alert')).toHaveText('Your session expired. Sign in again to continue.')
})
