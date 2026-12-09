import { expect, it } from 'vitest'
import { formatCurrency } from './currency'

it('formats rupees with Indian digit grouping and two decimal places', () => {
  expect(formatCurrency(125000)).toBe('₹1,25,000.00')
  expect(formatCurrency(28.5)).toBe('₹28.50')
})
