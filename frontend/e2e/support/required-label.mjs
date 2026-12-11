/** Match only the exact accessible label, with or without the required marker. */
export function requiredLabel(page, label) {
  const exact = { exact: true }
  return page.getByLabel(label, exact)
    .or(page.getByLabel(label + ' *', exact))
    .or(page.getByLabel(label + '*', exact))
}
