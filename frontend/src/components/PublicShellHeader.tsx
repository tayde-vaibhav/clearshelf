import { Link as RouterLink } from 'react-router'
import { Box } from '@mui/material'
import brandLogo from '../assets/clearshelf.svg'

export function PublicShellHeader() {
  return (
    <Box component="header" className="public-shell-header">
      <RouterLink className="brand" to="/dashboard" aria-label="Clearshelf home">
        <span className="brand-mark" aria-hidden="true"><img src={brandLogo} alt="" /></span>
        <span>Clearshelf<span className="brand-period" aria-hidden="true">.</span></span>
      </RouterLink>
    </Box>
  )
}
