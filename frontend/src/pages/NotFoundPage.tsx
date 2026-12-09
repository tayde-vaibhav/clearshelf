import { Link as RouterLink } from 'react-router'
import { Box, Button, Typography } from '@mui/material'
import { AppShell } from '../components/AppShell'
import { PublicShellHeader } from '../components/PublicShellHeader'

export function NotFoundPage() {
  return (
    <AppShell header={<PublicShellHeader />}>
      <Box className="not-found-page">
        <Typography className="eyebrow">404 · NOT FOUND</Typography>
        <Typography variant="h1">This page wandered off.</Typography>
        <Typography color="text.secondary">The address may be old, or the page may have moved.</Typography>
        <Button component={RouterLink} to="/dashboard" variant="contained">Back to overview</Button>
      </Box>
    </AppShell>
  )
}
