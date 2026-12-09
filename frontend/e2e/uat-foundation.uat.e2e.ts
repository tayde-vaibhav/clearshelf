import { test, expect } from './support/uat-fixtures'

test('@uat UAT1.persona-fixtures', async ({ visitor, user, admin }) => {
  await visitor.goto('/login')
  await expect(visitor.getByRole('button', { name: 'Sign in', exact: true })).toBeVisible()
  await expect(user).toHaveURL(/\/dashboard$/)
  await expect(admin).toHaveURL(/\/dashboard$/)
})
