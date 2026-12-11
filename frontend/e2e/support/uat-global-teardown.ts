import { rmSync } from 'node:fs'
import { request } from '@playwright/test'
import { API_ORIGIN, BASELINE_COUNT, QaFailure } from './qa-api'
import { hasUatAdminState, UAT_ADMIN_STATE_PATH } from './uat-fixtures'

export default async function globalTeardown(): Promise<void> {
  if (!hasUatAdminState()) return
  const api = await request.newContext({ baseURL: API_ORIGIN, storageState: UAT_ADMIN_STATE_PATH })
  try {
    const response = await api.get('/api/v1/products?page=0&size=1')
    const body = await response.json() as { totalElements?: unknown }
    if (response.status() !== 200 || body.totalElements !== BASELINE_COUNT) {
      throw new QaFailure('QA_CLEANUP_INCOMPLETE')
    }
  } finally {
    await api.dispose()
    rmSync(UAT_ADMIN_STATE_PATH, { force: true })
  }
}
