import { createTheme } from '@mui/material/styles'

export const chartColors = ['#24453d', '#6a9383', '#d37d59', '#91aa80', '#d5a85c', '#648493', '#a87d88', '#8a9eae', '#bf926d'] as const

export const theme = createTheme({
  palette: {
    mode: 'light',
    primary: { main: '#24453d', dark: '#1a332d', light: '#e4eee9' },
    secondary: { main: '#d37d59' },
    background: { default: '#f5f6f2', paper: '#ffffff' },
    text: { primary: '#21342e', secondary: '#52665b' },
    error: { main: '#b94f48' },
  },
  shape: { borderRadius: 8 },
  typography: {
    fontFamily: "'Manrope', ui-sans-serif, system-ui, sans-serif",
    h1: { fontWeight: 700, letterSpacing: '-0.045em' },
    h2: { fontWeight: 700, letterSpacing: '-0.035em' },
    h3: { fontWeight: 700, letterSpacing: '-0.03em' },
    button: { textTransform: 'none', fontWeight: 650 },
  },
  components: {
    MuiCard: { styleOverrides: { root: { border: '1px solid #e7eae5', boxShadow: 'none' } } },
    MuiButton: { styleOverrides: { root: { borderRadius: 8, minHeight: 42 } } },
    MuiOutlinedInput: { styleOverrides: { root: { borderRadius: 8, backgroundColor: '#fff' } } },
    MuiTableCell: { styleOverrides: { head: { color: '#52665b', fontSize: 12, fontWeight: 700 } } },
  },
})
