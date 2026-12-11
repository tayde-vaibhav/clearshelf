import { Box, Typography } from '@mui/material'
import { AUTHOR, COPYRIGHT_YEAR } from '../config/brand'

export function Footer() {
  return (
    <Box component="footer" className="app-footer">
      <Box className="footer-inner">
        <Typography variant="caption">Developed By: {AUTHOR}</Typography>
        <Typography variant="caption">@ {COPYRIGHT_YEAR}</Typography>
      </Box>
    </Box>
  )
}
