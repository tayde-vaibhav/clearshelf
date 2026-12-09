import type {} from '@testing-library/jest-dom/vitest'
import { act, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { useLocation } from 'react-router'
import { expect, it } from 'vitest'
import { api } from '../api/client'
import { AuthProvider, useAuth } from './AuthContext'
import { admin, apiUrl, deferred, reader, sessionHandler } from '../../test/fixtures'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { observeCookieCredentials } from '../../test/requests'

function SessionProbe() {
  const auth = useAuth()
  const location = useLocation()
  return <>
    <p role="status">{auth.loading ? 'Checking session' : auth.user?.username ?? 'Anonymous'}</p>
    <p>{auth.isAdmin ? 'Admin access' : 'No admin access'}</p>
    <span aria-label="Current route">{location.pathname}</span>
    <button onClick={() => { void auth.logout() }}>Log out</button>
  </>
}

function showSession(route = '/products') {
  return renderWithProviders(<AuthProvider><SessionProbe /></AuthProvider>, route)
}

it('shows loading until /me resolves, then restores an ADMIN session', async () => {
  const gate = deferred()
  server.use(http.get(`${apiUrl}/auth/me`, async () => { await gate.promise; return HttpResponse.json(admin) }))
  showSession()
  expect(screen.getByRole('status')).toHaveTextContent('Checking session')
  await act(async () => gate.resolve())
  await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent(admin.username))
  expect(screen.getByText('Admin access')).toBeInTheDocument()
})

it('restores a USER without granting ADMIN access', async () => {
  server.use(sessionHandler(reader))
  showSession()
  await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent(reader.username))
  expect(screen.getByText('No admin access')).toBeInTheDocument()
})

it('clears private cached data and redirects on a mid-session 401', async () => {
  server.use(sessionHandler(admin), http.get(`${apiUrl}/products/stats`, () => HttpResponse.json({ status: 401 }, { status: 401 })))
  const { queryClient } = showSession()
  await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent(admin.username))
  queryClient.setQueryData(['private-cache'], { private: true })
  await act(async () => { await api.stats().catch(() => undefined) })
  expect(screen.getByRole('status')).toHaveTextContent('Anonymous')
  expect(screen.getByLabelText('Current route')).toHaveTextContent('/login')
  expect(queryClient.getQueryCache().getAll()).toHaveLength(0)
})

it.each([false, true])('clears local access on logout even when remote logout fails: %s', async (fails) => {
  const order: string[] = []
  const usesCookies = observeCookieCredentials('/auth/logout')
  let validCsrf = false
  server.use(
    sessionHandler(reader),
    http.get(`${apiUrl}/auth/csrf`, () => { order.push('csrf'); return HttpResponse.json({ token: 'qa-csrf-fixture' }) }),
    http.post(`${apiUrl}/auth/logout`, ({ request }) => {
      order.push('logout')
      validCsrf = request.headers.get('X-XSRF-TOKEN') === 'qa-csrf-fixture'
      return fails ? HttpResponse.error() : new HttpResponse(null, { status: 204 })
    }),
  )
  const { queryClient } = showSession()
  await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent(reader.username))
  queryClient.setQueryData(['private-cache'], { private: true })
  await userEvent.setup().click(screen.getByRole('button', { name: 'Log out' }))
  await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Anonymous'))
  expect(order).toEqual(['csrf', 'logout'])
  expect(validCsrf).toBe(true)
  expect(usesCookies()).toBe(true)
  await waitFor(() => expect(screen.getByLabelText('Current route')).toHaveTextContent('/login'))
  expect(queryClient.getQueryCache().getAll()).toHaveLength(0)
})

it('handles an unavailable session service without granting access', async () => {
  server.use(http.get(`${apiUrl}/auth/me`, () => HttpResponse.error()))
  showSession('/login')
  await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Anonymous'))
  expect(screen.getByText('No admin access')).toBeInTheDocument()
})
