import { requiredLabel } from './required-label.mjs'
import type { Browser, BrowserContext, Page } from '@playwright/test'
import { existsSync, mkdirSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { test as base, expect, credentialsFor } from './fixtures'
import { QaApi, QaFailure, UI_ORIGIN } from './qa-api'

type UatFixtures = {
  visitor: Page
  user: Page
  admin: Page
}
type UatWorkerFixtures = {
  personaStates: {
    USER: Awaited<ReturnType<BrowserContext['storageState']>>
    ADMIN: Awaited<ReturnType<BrowserContext['storageState']>>
  }
}
const UAT_RESULTS_DIRECTORY = resolve(import.meta.dirname, '../../test-results')
export const UAT_ADMIN_STATE_PATH = resolve(UAT_RESULTS_DIRECTORY, '.uat-admin-state.json')

export function hasUatAdminState(): boolean {
  return existsSync(UAT_ADMIN_STATE_PATH)
}

async function signIn(page: Page, role: 'USER' | 'ADMIN'): Promise<void> {
  const username = role === 'ADMIN' ? 'admin' : 'user'
  const credentials = credentialsFor(role)
  await page.goto('/login')
  await requiredLabel(page, 'Username').fill(username)
  await requiredLabel(page, 'Password').fill(credentials.password)
  const response = page.waitForResponse(item => new URL(item.url()).pathname === '/api/v1/auth/login'
    && item.request().method() === 'POST')
  await page.getByRole('button', { name: 'Sign in', exact: true }).click()
  const status = (await response).status()
  if (status === 429) throw new QaFailure('QA_RATE_LIMITED')
  if (status !== 200) throw new QaFailure('QA_AUTH_FAILED')
  await expect(page).toHaveURL(`${UI_ORIGIN}/dashboard`)
}

async function stateFor(browser: Browser, role: 'USER' | 'ADMIN'):
Promise<Awaited<ReturnType<BrowserContext['storageState']>>> {
  const context = await browser.newContext({ baseURL: UI_ORIGIN, serviceWorkers: 'block' })
  try {
    const page = await context.newPage()
    await signIn(page, role)
    return await context.storageState()
  } finally {
    await context.close()
  }
}

export const test = base.extend<UatFixtures, UatWorkerFixtures>({
  personaStates: [async ({ browser }, provide) => {
    const states = { USER: await stateFor(browser, 'USER'), ADMIN: await stateFor(browser, 'ADMIN') }
    mkdirSync(UAT_RESULTS_DIRECTORY, { recursive: true })
    writeFileSync(UAT_ADMIN_STATE_PATH, JSON.stringify(states.ADMIN), { mode: 0o600 })
    await provide(states)
  }, { scope: 'worker' }],

  adminApi: [async ({ personaStates }, provide) => {
    const api = new QaApi('ADMIN', UI_ORIGIN, personaStates.ADMIN)
    try { await provide(api) } finally { api.dispose() }
  }, { scope: 'worker' }],

  context: async ({ browser, personaStates }, provide, info) => {
    const title = info.title
    const role = /(?:^|@uat\s+)A[1-5](?=\s|\.)/.test(title)
      || title === '@uat UAT1.admin-fixture'
      || /@uat\s+X1-dialog/.test(title) || /@uat\s+X2\./.test(title) ? 'ADMIN'
      : /(?:^|@uat\s+)U[1-5](?=\s|\.)/.test(title)
        || title === '@uat UAT1.user-fixture'
        || /@uat\s+X[34]\./.test(title) ? 'USER' : undefined
    const context = await browser.newContext({
      baseURL: UI_ORIGIN,
      serviceWorkers: 'block',
      ...(role ? { storageState: role === 'ADMIN' ? personaStates.ADMIN : personaStates.USER } : {}),
    })
    await provide(context)
    await context.close()
  },

  visitor: async ({ context }, provide) => {
    const page = await context.newPage()
    try { await provide(page) } finally { await page.close() }
  },
  user: async ({ context }, provide) => {
    const page = await context.newPage()
    try {
      await page.goto('/dashboard')
      await provide(page)
    } finally { await page.close() }
  },
  admin: async ({ context }, provide) => {
    const page = await context.newPage()
    try {
      await page.goto('/dashboard')
      await provide(page)
    } finally { await page.close() }
  },
})

export { expect, credentialsFor }
