import type {} from '@testing-library/jest-dom/vitest'
import { render, screen } from '@testing-library/react'
import { expect, it } from 'vitest'
import { Footer } from './Footer'

it('renders the developer attribution and fixed year in a footer landmark', () => {
  render(<Footer />)
  expect(screen.getByRole('contentinfo')).toHaveTextContent('Developed By: Vaibhav Tayde')
  expect(screen.getByRole('contentinfo')).toHaveTextContent('@ 2026')
})
