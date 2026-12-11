import { Component, type ErrorInfo, type ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import { Box, Button, CircularProgress, CssBaseline, ThemeProvider, Typography } from '@mui/material'
import { AuthProvider, useAuth } from './auth/AuthContext'
import { AppLayout } from './components/AppLayout'
import { AppShell } from './components/AppShell'
import { PublicShellHeader } from './components/PublicShellHeader'
import { DashboardPage } from './pages/DashboardPage'
import { LoginPage } from './pages/LoginPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { ProductFormPage } from './pages/ProductFormPage'
import { ProductsPage } from './pages/ProductsPage'
import { theme } from './theme'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: { retry: 1, refetchOnWindowFocus: false, staleTime: 20_000 },
  },
})


class AppErrorBoundary extends Component<{ children: ReactNode }, { error: Error | null }> {
  state = { error: null as Error | null }

  static getDerivedStateFromError(error: Error) {
    return { error }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('UI rendering failed', error, info.componentStack)
  }

  render() {
    if (this.state.error) {
      return (
        <AppShell header={<PublicShellHeader />}>
          <Box className="fatal-error" role="alert">
            <Typography variant="overline" color="primary">Something went wrong</Typography>
            <Typography variant="h3">We couldn’t render this page.</Typography>
            <Typography color="text.secondary">Try reloading. Your saved data hasn’t been changed.</Typography>
            <Button variant="contained" onClick={() => window.location.reload()}>Reload page</Button>
          </Box>
        </AppShell>
      )
    }
    return this.props.children
  }
}

function RequireAuth({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth()
  if (loading) {
    return <Box className="route-loading" aria-label="Checking your session"><CircularProgress /></Box>
  }
  if (!user) return <Navigate to="/login" replace />
  return children
}

function RequireAdmin({ children }: { children: ReactNode }) {
  const { isAdmin } = useAuth()
  return isAdmin ? children : <Navigate to="/products" replace />
}

function RouteTree() {
  const { user } = useAuth()
  return (
    <Routes>
      <Route path="/login" element={user ? <Navigate to="/dashboard" replace /> : <LoginPage />} />
      <Route element={<RequireAuth><AppLayout /></RequireAuth>}>
        <Route index element={<Navigate to="/dashboard" replace />} />
        <Route path="dashboard" element={<DashboardPage />} />
        <Route path="products" element={<ProductsPage />} />
        <Route path="products/new" element={<RequireAdmin><ProductFormPage /></RequireAdmin>} />
        <Route path="products/:id/edit" element={<RequireAdmin><ProductFormPage /></RequireAdmin>} />
      </Route>
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <ThemeProvider theme={theme}>
        <CssBaseline />
        <BrowserRouter basename={import.meta.env.BASE_URL}>
          <AppErrorBoundary>
            <AuthProvider>
              <RouteTree />
            </AuthProvider>
          </AppErrorBoundary>
        </BrowserRouter>
      </ThemeProvider>
    </QueryClientProvider>
  )
}
