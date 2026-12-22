import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, expect, test, vi } from 'vitest'
import { MemoryRouter } from 'react-router'
import App from './App.tsx'
import { reading, today } from './test/fakes.tsx'

const ada = { id: '1', email: 'ada@example.com', firstName: 'Ada', lastName: 'Lovelace' }

/** A small stand-in for the backend: one account, one session, and the same CSRF rule. */
function startBackend({ signedIn = false, registered = true } = {}) {
  const requests: string[] = []
  const state = { signedIn }

  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    const request = `${init.method ?? 'GET'} ${url}`
    requests.push(request)

    if (request === 'GET /api/users/me') {
      document.cookie = 'XSRF-TOKEN=token'
      return state.signedIn ? Response.json(ada) : new Response(null, { status: 401 })
    }
    if (request === 'GET /api/canvas') return Response.json({ origin: null, latestSync: null, choices: [], cardHidden: false })
    if (request === 'GET /api/today') return Response.json(today({ hasCurrentClasses: false }))
    if (request === 'GET /api/tips') return Response.json([])
    if (request === 'GET /api/reading') return Response.json(reading())
    if (new Headers(init.headers).get('X-XSRF-TOKEN') !== 'token') {
      return new Response(null, { status: 403 })
    }
    switch (request) {
      case 'POST /api/users': {
        if (registered) {
          return Response.json({ errors: { email: 'An account with this email already exists' } }, { status: 409 })
        }
        expect(JSON.parse(init.body as string)).toEqual({
          firstName: 'Ada',
          lastName: 'Lovelace',
          email: 'ada@example.com',
          password: 'correct horse',
        })
        return Response.json(ada, { status: 201 })
      }
      case 'POST /api/auth/login': {
        const form = new URLSearchParams(init.body as URLSearchParams)
        if (form.get('email') !== ada.email || form.get('password') !== 'correct horse') {
          return new Response(null, { status: 401 })
        }
        state.signedIn = true
        return new Response(null, { status: 204 })
      }
      case 'POST /api/auth/logout':
        state.signedIn = false
        return new Response(null, { status: 204 })
    }
    throw new Error(`Unexpected request: ${request}`)
  })
  return requests
}

function renderApp(queryClient = new QueryClient()) {
  render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter>
        <App />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

function fill(values: Record<string, string>) {
  for (const [label, value] of Object.entries(values)) {
    fireEvent.change(screen.getByLabelText(label), { target: { value } })
  }
}

function press(name: string) {
  fireEvent.click(screen.getByRole('button', { name }))
}

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=; max-age=0'
})

test('logs in', async () => {
  startBackend()
  renderApp()

  await screen.findByRole('heading', { name: 'Log in' })
  fill({ Email: 'ada@example.com', Password: 'correct horse' })
  press('Log in')

  expect(await screen.findByRole('heading', { name: 'Today' })).toBeInTheDocument()
})

test('explains a wrong password', async () => {
  startBackend()
  renderApp()

  await screen.findByRole('heading', { name: 'Log in' })
  fill({ Email: 'ada@example.com', Password: 'wrong password' })
  press('Log in')

  expect(await screen.findByRole('alert')).toHaveTextContent('Email or password is incorrect')
})

test('creates an account and logs straight in', async () => {
  startBackend({ registered: false })
  renderApp()

  await screen.findByRole('heading', { name: 'Log in' })
  press('Create an account')
  fill({
    'First name': 'Ada',
    'Last name': 'Lovelace',
    Email: 'ada@example.com',
    Password: 'correct horse',
  })
  press('Create account')

  expect(await screen.findByRole('heading', { name: 'Today' })).toBeInTheDocument()
})

test('shows a rejected field next to its input', async () => {
  startBackend()
  renderApp()

  await screen.findByRole('heading', { name: 'Log in' })
  press('Create an account')
  fill({
    'First name': 'Ada',
    'Last name': 'Lovelace',
    Email: 'ada@example.com',
    Password: 'correct horse',
  })
  press('Create account')

  await screen.findByText('An account with this email already exists')
  expect(screen.getByLabelText('Email')).toHaveAccessibleDescription('An account with this email already exists')
  expect(screen.getByLabelText('Email')).toBeInvalid()
})

test('keeps the session after a reload, and logs out', async () => {
  startBackend({ signedIn: true })
  renderApp()

  await screen.findByRole('heading', { name: 'Today' })
  press('Log out')

  expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument()
})

test('fetches a CSRF token first when the cookie is missing', async () => {
  const requests = startBackend()
  renderApp()
  await screen.findByRole('heading', { name: 'Log in' })
  document.cookie = 'XSRF-TOKEN=; max-age=0'

  fill({ Email: 'ada@example.com', Password: 'correct horse' })
  press('Log in')

  await screen.findByRole('heading', { name: 'Today' })
  expect(requests.slice(0, 3)).toEqual(['GET /api/users/me', 'GET /api/users/me', 'POST /api/auth/login'])
})

test('says when the backend cannot be reached', async () => {
  // Vite's proxy answers with a 5xx when nothing is listening on port 8080.
  vi.stubGlobal('fetch', async () => new Response(null, { status: 502 }))
  renderApp()

  expect(await screen.findByRole('alert')).toHaveTextContent('Could not reach the server')
  expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
})

test('forgets the previous account’s classes when someone else logs in', async () => {
  startBackend()
  const queryClient = new QueryClient()
  queryClient.setQueryData(['course', 'c1'], { name: 'Someone else’s class' })
  renderApp(queryClient)

  await screen.findByRole('heading', { name: 'Log in' })
  fill({ Email: 'ada@example.com', Password: 'correct horse' })
  press('Log in')
  await screen.findByRole('heading', { name: 'Today' })

  expect(queryClient.getQueryData(['course', 'c1'])).toBeUndefined()
})
