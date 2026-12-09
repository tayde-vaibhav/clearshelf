import type { ReactNode } from 'react'
import { Card, CardContent } from '@mui/material'

export function FormCard({ children }: { children: ReactNode }) {
  return <Card className="form-card"><CardContent>{children}</CardContent></Card>
}
