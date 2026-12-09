import { test, expect, credentialsFor } from './support/uat-fixtures'
import { UI_ORIGIN } from './support/qa-api'

test('@uat X1.keyboard-login', async ({ visitor }) => {
  await visitor.goto('/login')
  await visitor.keyboard.insertText('user')
  await visitor.keyboard.press('Tab')
  await visitor.keyboard.insertText(credentialsFor('USER').password)
  await visitor.keyboard.press('Tab')
  await visitor.keyboard.press('Enter')
  await expect(visitor).toHaveURL(`${UI_ORIGIN}/dashboard`)
})

test('@uat X1-dialog-focus-trap-and-restore', async ({ admin, qaProducts }) => {
  const product = await qaProducts.create(qaProducts.input('keyboard-dialog'))
  await admin.goto('/products')
  const category = admin.waitForResponse(response => {
    const url = new URL(response.url())
    return url.pathname === '/api/v1/products' && url.searchParams.get('category') === qaProducts.scope
      && response.request().method() === 'GET'
  })
  await admin.getByRole('combobox', { name: 'Category', exact: true }).click()
  await admin.getByRole('option', { name: qaProducts.scope, exact: true }).click()
  expect((await category).status()).toBe(200)
  const trigger = admin.getByRole('button', { name: `Delete ${product.name}`, exact: true })
  await trigger.focus()
  await admin.keyboard.press('Enter')
  const dialog = admin.getByRole('dialog', { name: 'Remove this product?', exact: true })
  const keep = dialog.getByRole('button', { name: 'Keep product', exact: true })
  const remove = dialog.getByRole('button', { name: 'Remove product', exact: true })
  await expect(keep).toBeFocused()
  await admin.keyboard.press('Tab')
  await expect(remove).toBeFocused()
  await admin.keyboard.press('Tab')
  await expect(keep).toBeFocused()
  await admin.keyboard.press('Escape')
  await expect(dialog).toBeHidden()
  await expect(trigger).toBeFocused()
})

test('@uat X2.phone-width-footer-and-brand', async ({ admin }) => {
  await admin.setViewportSize({ width: 360, height: 800 })
  for (const path of ['/dashboard', '/products', '/products/new', '/qa-uat-x2-not-found']) {
    await admin.goto(path)
    await expect.poll(() => admin.evaluate(() => document.documentElement.scrollWidth))
      .toBeLessThanOrEqual(360)
    await expect(admin.getByRole('link', { name: 'Clearshelf home', exact: true })).toBeVisible()
    const footer = admin.getByRole('contentinfo')
    await expect(footer).toContainText('Written By: Vaibhav Tayde')
    await expect(footer).toContainText('© 2026')
  }
})

test('@uat X3.backend-slow-state-shows-loading-and-friendly-error', async ({ user }) => {
  let release: () => void = () => {}
  const gate = new Promise<void>(resolve => { release = resolve })
  await user.goto('/dashboard')
  await user.route(url => url.origin === UI_ORIGIN && url.pathname === '/api/v1/products'
    && url.searchParams.get('page') === '0', async route => {
    await gate
    await route.abort('failed')
  })
  try {
    await user.getByRole('link', { name: 'Products', exact: true }).click()
    await expect(user.getByRole('table', { name: 'Product catalogue', exact: true })
      .locator('.MuiSkeleton-root')).toHaveCount(5)
    release()
    await expect(user.getByRole('alert')).toContainText('Products could not be loaded')
    await expect(user.locator('.fatal-error')).toHaveCount(0)
  } finally {
    release()
  }
})

test('@uat X4.user-role-blocks-every-write-path', async ({ user }) => {
  const writes: string[] = []
  user.on('request', request => {
    if (request.url().includes('/api/v1/products')
        && !['GET', 'HEAD', 'OPTIONS'].includes(request.method())) writes.push(request.method())
  })
  await user.goto('/products')
  await expect(user.getByRole('link', { name: 'Add product', exact: true })).toHaveCount(0)
  await user.goto('/products/new')
  await expect(user).toHaveURL(`${UI_ORIGIN}/products`)
  await expect(user.getByRole('button', { name: /^(?:Create|Save|Delete|Remove)/, includeHidden: true }))
    .toHaveCount(0)
  expect(writes).toEqual([])
})
