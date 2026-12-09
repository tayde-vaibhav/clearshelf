import type { ReactNode } from 'react'
import { Box, Typography } from '@mui/material'

export function PageHeader({ eyebrow, title, description, action }: { eyebrow?: string; title: string; description?: string; action?: ReactNode }) {
  return (
    <Box className="page-heading">
      <Box>
        {eyebrow && <Typography className="eyebrow">{eyebrow}</Typography>}
        <Typography component="h1" variant="h2">{title}</Typography>
        {description && <Typography color="text.secondary" sx={{ mt: 0.7 }}>{description}</Typography>}
      </Box>
      {action}
    </Box>
  )
}
