import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// Deliberately separate from Vite's application config: no dotenv or dev proxy.
export default defineConfig({
  envDir: false,
  test: {
    projects: [
      {
        extends: false,
        envDir: false,
        test: {
          name: 'node',
          environment: 'node',
          include: ['src/**/*.test.ts', '*.test.ts', 'server/**/*.test.mjs', 'e2e/support/**/*.test.{ts,mjs}'],
        },
      },
      {
        extends: false,
        envDir: false,
        plugins: [react()],
        test: {
          name: 'components',
          environment: 'jsdom',
          environmentOptions: { jsdom: { url: 'http://localhost:5173/' } },
          include: ['src/**/*.test.tsx', 'test/**/*.test.tsx'],
          setupFiles: ['./test/setup.ts'],
          env: { VITE_API_BASE_URL: '/api' },
        },
      },
    ],
    coverage: {
      provider: 'v8',
      // Explicitly include unimported application modules, not QA/server helpers.
      include: ['src/**/*.{ts,tsx}'],
      exclude: ['src/**/*.test.{ts,tsx}', 'src/**/*.d.ts'],
      reporter: ['text', 'json-summary', 'html', 'lcov'],
      reportsDirectory: './coverage',
      thresholds: {
        lines: 80,
        statements: 80,
        functions: 75,
        branches: 75,
      },
    },
  },
})
