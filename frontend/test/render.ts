import { createElement, useEffect, type ReactElement, type ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { MemoryRouter } from 'react-router'

export function renderWithProviders(ui: ReactElement, route = '/') {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false, gcTime: 0 },
      mutations: { retry: false },
    },
  })
  function Wrapper({ children }: { children: ReactNode }) {
    useEffect(() => () => queryClient.clear(), [])
    return createElement(QueryClientProvider, { client: queryClient },
      createElement(MemoryRouter, { initialEntries: [route] }, children))
  }
  return { ...render(ui, { wrapper: Wrapper }), queryClient }
}
