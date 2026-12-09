import type {} from '@testing-library/jest-dom/vitest'
import { render, screen } from '@testing-library/react'
import { expect, it } from 'vitest'
import { AppShell } from './AppShell'

it('renders header, main, and footer landmarks', () => {
  render(<AppShell header={<header>Header</header>}><p>Content</p></AppShell>)
  expect(screen.getByRole('banner')).toHaveTextContent('Header')
  expect(screen.getByRole('main')).toHaveTextContent('Content')
  expect(screen.getByRole('contentinfo')).toBeInTheDocument()
})
