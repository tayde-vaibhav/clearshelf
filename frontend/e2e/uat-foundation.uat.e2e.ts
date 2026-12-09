import { test, expect } from './support/uat-fixtures'

test('@uat UAT1.visitor-fixture', async ({ visitor }) => {
  await visitor.goto('/login')
  await expect(visitor.getByRole('button', { name: 'Sign in', exact: true })).toBeVisible()
})

test('@uat UAT1.user-fixture', async ({ user }) => {
  await expect(user).toHaveURL(/\/dashboard$/)
})

test('@uat UAT1.admin-fixture', async ({ admin }) => {
  await expect(admin).toHaveURL(/\/dashboard$/)
})
