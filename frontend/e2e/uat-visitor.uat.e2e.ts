import { requiredLabel } from './support/required-label.mjs'
import { randomUUID } from 'node:crypto'
import { test, expect } from './support/uat-fixtures'
import { UI_ORIGIN } from './support/qa-api'

test('@uat V1 visitor-login-protection-and-404', async ({ visitor }) => {
  await test.step('protected pages redirect to login', async () => {
    for (const path of ['/products', '/dashboard']) {
      await visitor.goto(path)
      await expect(visitor).toHaveURL(`${UI_ORIGIN}/login`)
      await expect(visitor.getByRole('button', { name: 'Sign in', exact: true })).toBeVisible()
    }
  })

  await test.step('wrong credentials show an error without a session', async () => {
    await requiredLabel(visitor, 'Username').fill('admin')
    await requiredLabel(visitor, 'Password').fill(randomUUID())
    const response = visitor.waitForResponse(item => new URL(item.url()).pathname === '/api/v1/auth/login'
      && item.request().method() === 'POST')
    await visitor.getByRole('button', { name: 'Sign in', exact: true }).click()
    expect((await response).status()).toBe(401)
    await expect(visitor.getByRole('alert')).toBeVisible()
    await expect(visitor).toHaveURL(`${UI_ORIGIN}/login`)
    expect(await visitor.evaluate(async () => (await fetch('/api/v1/auth/me', {
      credentials: 'include',
    })).status)).toBe(401)
  })

  await test.step('unknown URL renders the 404 page', async () => {
    await visitor.goto('/qa-uat-unknown-route')
    await expect(visitor.getByText('404 · NOT FOUND', { exact: true })).toBeVisible()
  })
})
