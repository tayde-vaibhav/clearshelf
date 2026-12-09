import type { Locator, Page, Response } from '@playwright/test'
import type { Product, ProductRequest, ProductUpdateRequest } from '../src/api/client'
import { test, expect } from './support/uat-fixtures'
import { UI_ORIGIN } from './support/qa-api'
import { formLabelPattern } from './support/form-label'

function field(page: Page, label: string): Locator {
  return page.getByLabel(formLabelPattern(label))
}

async function fillForm(page: Page, input: ProductRequest | ProductUpdateRequest): Promise<void> {
  await field(page, 'Product name').fill(input.name)
  await field(page, 'Category').fill(input.category)
  await field(page, 'Price').fill(String(input.price))
  await field(page, 'Stock quantity').fill(String(input.stock))
  await field(page, 'Description').fill(input.description)
  await field(page, 'Tags').fill(input.tags.join(', '))
  await page.getByLabel('Specifications (JSON)', { exact: true }).fill(JSON.stringify(input.specs))
}

function mutationResponse(page: Page, method: string, id?: string): Promise<Response> {
  return page.waitForResponse(response => new URL(response.url()).pathname ===
    `/api/v1/products${id ? `/${encodeURIComponent(id)}` : ''}`
    && response.request().method() === method)
}

test('@uat A1.admin-sees-write-actions', async ({ admin }) => {
  await admin.goto('/products')
  await expect(admin.getByRole('link', { name: 'Add product', exact: true })).toBeVisible()
  await expect(admin.getByRole('table', { name: 'Product catalogue', exact: true })
    .getByRole('columnheader', { name: 'Actions', exact: true })).toBeVisible()
})

test('@uat A2.admin-create-validates-and-searches', async ({ admin, qaProducts, adminApi }) => {
  await admin.goto('/products/new')
  const input = qaProducts.input('ui-created')
  let creates = 0
  admin.on('request', request => {
    if (new URL(request.url()).pathname === '/api/v1/products' && request.method() === 'POST') creates++
  })

  await field(admin, 'Product name').fill('')
  await field(admin, 'Price').fill('-1')
  await field(admin, 'Stock quantity').fill('1.5')
  await field(admin, 'Tags').fill(Array.from({ length: 21 }, (_, index) => `qa-tag-${index}`).join(', '))
  await admin.getByRole('button', { name: 'Create product', exact: true }).click()
  for (const label of ['Product name', 'Price', 'Stock quantity', 'Tags']) {
    await expect(field(admin, label)).toHaveAttribute('aria-invalid', 'true')
  }
  expect(creates).toBe(0)
  expect(await adminApi.totalProducts()).toBe(500)

  await fillForm(admin, input)
  const createdResponse = mutationResponse(admin, 'POST')
  await admin.getByRole('button', { name: 'Create product', exact: true }).click()
  const created = await (await createdResponse).json() as Product
  expect(created.name).toBe(input.name)
  await expect(admin).toHaveURL(`${UI_ORIGIN}/products`)
  expect(await adminApi.totalProducts()).toBe(501)

  const search = admin.getByRole('textbox', { name: 'Search products', exact: true })
  const searched = admin.waitForResponse(response => {
    const url = new URL(response.url())
    return url.pathname === '/api/v1/products' && url.searchParams.get('q') === input.name
      && response.request().method() === 'GET'
  })
  await search.fill(input.name)
  const searchResponse = await searched
  expect(searchResponse.status()).toBe(200)
  const searchPage = await searchResponse.json() as { totalElements: number; content: Product[] }
  expect(searchPage.totalElements).toBeGreaterThan(0)
  expect(searchPage.content.some(product => product.name === input.name)).toBe(true)
  const rows = admin.getByRole('table', { name: 'Product catalogue', exact: true }).getByRole('row')
  await expect(rows).toHaveCount(searchPage.content.length + 1)
  await expect(rows.nth(1)).toContainText(input.name)
  expect(created.id).toBeTruthy()
})

test('@uat A3.admin-edit-persists-and-reports-conflict', async ({ admin, qaProducts, adminApi }) => {
  const product = await qaProducts.create(qaProducts.input('edit-check'))
  const edited: ProductUpdateRequest = {
    ...qaProducts.input('edit-check'), name: `${qaProducts.scope}-edited`, version: product.version,
  }
  await admin.goto(`/products/${encodeURIComponent(product.id)}/edit`)
  await fillForm(admin, edited)
  const updatedResponse = mutationResponse(admin, 'PUT', product.id)
  await admin.getByRole('button', { name: 'Save changes', exact: true }).click()
  const updated = await (await updatedResponse).json() as Product
  expect(updated.name).toBe(edited.name)
  await admin.goto(`/products/${encodeURIComponent(product.id)}/edit`)
  await admin.reload()
  await expect(field(admin, 'Product name')).toHaveValue(edited.name)

  const concurrent = await qaProducts.update(updated, {
    ...edited, name: `${qaProducts.scope}-concurrent`, version: updated.version,
  })
  await field(admin, 'Product name').fill(`${qaProducts.scope}-stale-ui`)
  const conflict = mutationResponse(admin, 'PUT', product.id)
  await admin.getByRole('button', { name: 'Save changes', exact: true }).click()
  expect((await conflict).status()).toBe(409)
  await expect(admin.getByRole('alert')).not.toHaveText('')
  expect(await adminApi.product(product.id)).toMatchObject({ name: concurrent.name, version: concurrent.version })
  await admin.reload()
  await expect(field(admin, 'Product name')).toHaveValue(concurrent.name)
})

test('@uat A4.admin-delete-confirms-cancels-and-refreshes', async ({ admin, qaProducts, adminApi }) => {
  const product = await qaProducts.create(qaProducts.input('delete-check'))
  await admin.goto('/products')
  const filtered = admin.waitForResponse(response => {
    const url = new URL(response.url())
    return url.pathname === '/api/v1/products' && url.searchParams.get('category') === qaProducts.scope
      && response.request().method() === 'GET'
  })
  await admin.getByRole('combobox', { name: 'Category', exact: true }).click()
  await admin.getByRole('option', { name: qaProducts.scope, exact: true }).click()
  expect((await filtered).status()).toBe(200)
  const remove = admin.getByRole('button', { name: `Delete ${product.name}`, exact: true })
  await remove.click()
  const dialog = admin.getByRole('dialog', { name: 'Remove this product?', exact: true })
  await dialog.getByRole('button', { name: 'Keep product', exact: true }).click()
  await expect(remove).toBeVisible()
  expect(await adminApi.product(product.id)).not.toBeNull()

  await remove.click()
  const deleted = mutationResponse(admin, 'DELETE', product.id)
  await dialog.getByRole('button', { name: 'Remove product', exact: true }).click()
  expect((await deleted).status()).toBe(204)
  await expect(remove).toHaveCount(0)
  await expect(admin.getByText('Nothing in this view yet', { exact: true })).toBeVisible()
  expect(await adminApi.product(product.id)).toBeNull()
})

test('@uat A5.dashboard-reflects-created-and-deleted-products', async ({ admin, qaProducts, adminApi }) => {
  const product = await qaProducts.create(qaProducts.input('dashboard-check'))
  await admin.goto('/dashboard')
  const metric = admin.locator('.metric-card').filter({
    has: admin.getByText('PRODUCTS IN CATALOGUE', { exact: true }),
  }).locator('.metric-value')
  await expect(metric).toHaveText('501')
  await qaProducts.delete(product)
  await admin.reload()
  await expect(metric).toHaveText('500')
  expect(await adminApi.totalProducts()).toBe(500)
})
