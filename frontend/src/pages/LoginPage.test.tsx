import type {} from '@testing-library/jest-dom/vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { expect, it } from 'vitest'
import { AuthProvider } from '../auth/AuthContext'
import { LoginPage } from './LoginPage'
import { apiUrl, reader, sessionHandler } from '../../test/fixtures'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { observeCookieCredentials } from '../../test/requests'

function showLogin() {
  server.use(sessionHandler(null))
  return renderWithProviders(<AuthProvider><Routes>
    <Route path="/login" element={<LoginPage />} />
    <Route path="/dashboard" element={<h1>Signed-in destination</h1>} />
  </Routes></AuthProvider>, '/login')
}

async function fillLogin() {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText(/username/i), '  qa-user  ')
  // Synthetic, ephemeral input only; never use real session credentials.
  await user.type(screen.getByLabelText(/password/i), crypto.randomUUID())
  return user
}

it('shows all illustrative catalog prices in rupees before sign-in', () => {
  showLogin()
  const preview = screen.getByRole('table', { name: 'Example products' })
  for (const price of ['₹49.00', '₹39.00', '₹19.00', '₹12.00', '₹89.00']) {
    expect(preview).toHaveTextContent(price)
  }
  expect(preview).not.toHaveTextContent(/\$/)
})

it('labels the form and disables submission until both fields are filled', async () => {
  showLogin()
  expect(screen.getByRole('heading', { name: 'Sign in to Clearshelf' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Sign in' })).toBeDisabled()
  await fillLogin()
  expect(screen.getByRole('button', { name: 'Sign in' })).toBeEnabled()
})

it('fetches CSRF before login, trims username and navigates after success', async () => {
  const order: string[] = []
  const usesCookies = observeCookieCredentials('/auth/login')
  const checks = { username: false, passwordPresent: false, declaredFields: false, csrf: false, credentials: false }
  server.use(
    http.get(`${apiUrl}/auth/csrf`, () => { order.push('csrf'); return HttpResponse.json({ token: 'qa-csrf-fixture' }) }),
    http.post(`${apiUrl}/auth/login`, async ({ request }) => {
      order.push('login')
      const body = await request.json() as Record<string, unknown>
      checks.username = body.username === reader.username
      checks.passwordPresent = typeof body.password === 'string'
      checks.declaredFields = Object.keys(body).sort().join(',') === 'password,username'
      checks.csrf = request.headers.get('X-XSRF-TOKEN') === 'qa-csrf-fixture'
      return HttpResponse.json(reader)
    }),
  )
  showLogin()
  const user = await fillLogin()
  await user.click(screen.getByRole('button', { name: 'Sign in' }))
  expect(await screen.findByRole('heading', { name: 'Signed-in destination' })).toBeInTheDocument()
  expect(order).toEqual(['csrf', 'login'])
  expect({ ...checks, credentials: usesCookies() }).toEqual({ username: true, passwordPresent: true, declaredFields: true, csrf: true, credentials: true })
  expect(localStorage.length).toBe(0)
  expect(sessionStorage.length).toBe(0)
})

it('shows a login ProblemDetail without navigating and permits another attempt', async () => {
  server.use(
    http.get(`${apiUrl}/auth/csrf`, () => HttpResponse.json({ token: 'qa-csrf-fixture' })),
    http.post(`${apiUrl}/auth/login`, () => HttpResponse.json({ status: 401, detail: 'Invalid credentials' }, { status: 401 })),
  )
  showLogin()
  const user = await fillLogin()
  await user.click(screen.getByRole('button', { name: 'Sign in' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Invalid credentials')
  expect(screen.queryByText('Signed-in destination')).not.toBeInTheDocument()
  await waitFor(() => expect(screen.getByRole('button', { name: 'Sign in' })).toBeEnabled())
})

it('shows the network fallback when the sign-in request fails', async () => {
  server.use(
    http.get(`${apiUrl}/auth/csrf`, () => HttpResponse.json({ token: 'qa-csrf-fixture' })),
    http.post(`${apiUrl}/auth/login`, () => HttpResponse.error()),
  )
  showLogin()
  const user = await fillLogin()
  await user.click(screen.getByRole('button', { name: 'Sign in' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Unable to reach the sign-in service')
})

it('does not submit login when CSRF acquisition fails', async () => {
  let loginCalls = 0
  server.use(
    http.get(`${apiUrl}/auth/csrf`, () => HttpResponse.json({ status: 503, detail: 'Try again later' }, { status: 503 })),
    http.post(`${apiUrl}/auth/login`, () => { loginCalls += 1; return HttpResponse.json(reader) }),
  )
  showLogin()
  const user = await fillLogin()
  await user.click(screen.getByRole('button', { name: 'Sign in' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Try again later')
  expect(loginCalls).toBe(0)
})
