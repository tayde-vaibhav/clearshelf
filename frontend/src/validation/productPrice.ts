/** The existing backend-compatible price grammar: positive, 12 whole digits, 2 decimals. */
export function isValidProductPrice(value: string): boolean {
  if (value.length > 15) return false
  const dot = value.indexOf('.')
  if (dot === -1) return /^\d{1,12}$/.test(value) && Number(value) > 0
  return /^\d{1,12}$/.test(value.slice(0, dot))
    && /^\d{1,2}$/.test(value.slice(dot + 1))
    && Number(value) > 0
}
