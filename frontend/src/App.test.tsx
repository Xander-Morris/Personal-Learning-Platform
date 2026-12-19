import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { expect, test, vi } from 'vitest'
import App from './App.tsx'

function renderApp(fetchMock: typeof fetch) {
  vi.stubGlobal('fetch', fetchMock)
  render(
    <QueryClientProvider client={new QueryClient()}>
      <App />
    </QueryClientProvider>,
  )
}

test('shows both services connected', async () => {
  renderApp(async () => Response.json({ backend: 'UP', database: 'UP' }))

  expect(await screen.findByText('Backend: connected')).toBeInTheDocument()
  expect(screen.getByText('Database: connected')).toBeInTheDocument()
})

test('shows when only the database is down', async () => {
  renderApp(async () => Response.json({ backend: 'UP', database: 'DOWN' }))

  expect(await screen.findByText('Database: not connected')).toBeInTheDocument()
  expect(screen.getByText('Backend: connected')).toBeInTheDocument()
})

test('shows an error when the backend cannot be reached', async () => {
  // Vite's proxy answers with a 5xx when nothing is listening on port 8080.
  renderApp(async () => new Response(null, { status: 502 }))

  expect(await screen.findByRole('alert')).toHaveTextContent('Is it running on port 8080?')
  expect(screen.getByText('Backend: not connected')).toBeInTheDocument()
  expect(screen.getByText('Database: unknown')).toBeInTheDocument()
})
