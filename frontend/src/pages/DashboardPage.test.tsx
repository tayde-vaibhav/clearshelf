import type {} from '@testing-library/jest-dom/vitest'
import { screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { expect, it } from 'vitest'
import { apiUrl, deferred } from '../../test/fixtures'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { DashboardPage } from './DashboardPage'

it('replaces both loading charts with an empty catalogue state', async () => {
  const response = deferred()
  server.use(http.get(`${apiUrl}/products/stats`, async () => {
    await response.promise
    return HttpResponse.json([])
  }))

  renderWithProviders(<DashboardPage />, '/dashboard')
  expect(screen.getAllByLabelText('Loading chart')).toHaveLength(2)
  response.resolve()

  expect(await screen.findAllByText('No category data to chart yet.')).toHaveLength(2)
  expect(screen.getAllByText('0')).toHaveLength(2)
  expect(screen.queryByLabelText('Loading chart')).not.toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})
