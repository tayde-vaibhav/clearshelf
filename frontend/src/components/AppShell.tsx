import type { ReactNode } from 'react'
import { Box } from '@mui/material'
import { Footer } from './Footer'

export function AppShell({ header, children }: { header?: ReactNode; children: ReactNode }) {
  return (
    <Box className="app-frame">
      {header}
      <Box component="main" className="shell-main">{children}</Box>
      <Footer />
    </Box>
  )
}
