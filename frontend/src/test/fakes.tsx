import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { vi } from 'vitest'
import type { Envelope, FromExtension, ToExtension } from '../../../shared/extension-messages.ts'
import type { CourseSummary } from '../api/courses.ts'
import type { Reading } from '../api/reading.ts'
import type { Today, WorkItem } from '../api/today.ts'
import type { CanvasSync } from '../api/canvas.ts'
import App from '../App.tsx'

export const CANVAS = 'https://canvas.example.edu'

export const calculus: CourseSummary = {
  id: 'c1',
  canvasId: '1',
  name: 'Calculus I',
  code: 'MAT 265',
  termName: 'Spring 2027',
  canvasUrl: `${CANVAS}/courses/1`,
  syncedAt: new Date(Date.now() - 2 * 60 * 60 * 1000).toISOString(),
  current: true,
}

export const homework: WorkItem = {
  assignmentId: 'a4', name: 'Homework 4', courseCode: '2026FallB-X-MAT265-70922', dueAt: new Date(Date.now() + 3 * 86_400_000).toISOString(),
  url: `${CANVAS}/a/4`, missing: false, topics: [{ id: 't1', name: 'Chain rule' }],
  startWith: { title: 'Lecture 9.pptx', pages: [12, 13, 14, 20], url: `${CANVAS}/f/9` },
}

export function today(more: Partial<Today> = {}): Today {
  return { updatedAt: new Date(Date.now() - 5 * 60_000).toISOString(), hasCurrentClasses: true, doNext: [], learn: [], review: [], ...more }
}

export function reading(more: Partial<Reading> = {}): Reading {
  return { left: 0, failed: 0, skipped: [], paused: false, offline: false, ...more }
}

export function sync(more: Partial<CanvasSync> = {}): CanvasSync {
  return {
    id: 's1', status: 'DONE', courseIds: ['1'], coursesTotal: 1, coursesDone: 1, filesTotal: 0, filesDone: 0,
    currentStep: null, skipped: [], startedAt: '2026-12-21T10:00:00Z', finishedAt: '2026-12-21T10:01:00Z', ...more,
  }
}

type Answer = unknown | ((body: unknown) => unknown)

/** A signed-in backend. Functions are called each time, so an answer can change during a test. */
export function fakeBackend(answers: Record<string, Answer> = {}) {
  const requests: { request: string; body: unknown }[] = []
  const all: Record<string, Answer> = {
    'GET /api/users/me': { id: '1', email: 'ada@example.com', firstName: 'Ada', lastName: 'Lovelace' },
    'GET /api/canvas': { origin: null, latestSync: null, choices: [], cardHidden: false },
    'GET /api/courses': [],
    'GET /api/today': today({ updatedAt: null, hasCurrentClasses: false }),
    'GET /api/reading': reading(),
    'GET /api/tips': [],
    ...answers,
  }
  document.cookie = 'XSRF-TOKEN=token'
  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    const request = `${init.method ?? 'GET'} ${url}`
    const body = typeof init.body === 'string' ? JSON.parse(init.body) : undefined
    requests.push({ request, body })
    if (!(request in all)) return Response.json({ detail: 'Not found' }, { status: 404 })
    const answer = all[request]
    const result = await (typeof answer === 'function' ? answer(body) : answer)
    if (result instanceof Response) return result
    return result === undefined ? new Response(null, { status: 204 }) : Response.json(result)
  })
  return requests
}

/** Stands in for the installed extension. jsdom doesn't say where a posted message came from, so this does. */
export function fakeExtension(answer: (message: ToExtension) => FromExtension | null) {
  const messages: ToExtension[] = []
  vi.spyOn(window, 'postMessage').mockImplementation(((envelope: Envelope) => {
    if (envelope.source !== 'learning-platform-site') return
    messages.push(envelope.message)
    const message = answer(envelope.message)
    if (!message) return
    const data: Envelope = { source: 'learning-platform-extension', id: envelope.id, message }
    window.dispatchEvent(new MessageEvent('message', { data, source: window, origin: location.origin }))
  }) as typeof window.postMessage)
  return messages
}

export function useBrowser(userAgent: string) {
  vi.spyOn(navigator, 'userAgent', 'get').mockReturnValue(userAgent)
}

export const CHROME = 'Mozilla/5.0 (Windows NT 10.0) AppleWebKit/537.36 Chrome/140.0.0.0 Safari/537.36'

export function renderApp(path = '/') {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={[path]}>
        <App />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}
