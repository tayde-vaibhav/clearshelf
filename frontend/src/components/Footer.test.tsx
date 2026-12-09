import type {} from '@testing-library/jest-dom/vitest'
import { render, screen } from '@testing-library/react'
import { expect, it } from 'vitest'
import { Footer } from './Footer'

it('renders the configured author and fixed copyright year in a footer landmark', () => {
  render(<Footer />)
  expect(screen.getByRole('contentinfo')).toHaveTextContent('Written By: Vaibhav Tayde')
  expect(screen.getByRole('contentinfo')).toHaveTextContent('© 2026')
})
