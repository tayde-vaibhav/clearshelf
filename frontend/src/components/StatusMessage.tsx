import type { ReactNode } from 'react'
import { Alert, Box, CircularProgress, Typography } from '@mui/material'

export function StatusMessage({ type, children, action }: { type: 'loading' | 'empty' | 'error'; children: ReactNode; action?: ReactNode }) {
  if (type === 'loading') return <Box className="status-message" aria-label="Loading"><CircularProgress size={28} /></Box>
  if (type === 'error') return <Alert severity="error" action={action}>{children}</Alert>
  return <Box className="status-message"><Typography color="text.secondary">{children}</Typography></Box>
}
