import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { vi } from 'vitest'
import type { Envelope, FromExtension, ToExtension } from '../../../shared/extension-messages.ts'
import type { Course, CourseSummary } from '../api/courses.ts'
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
}

export const calculusDetail: Course = {
  ...calculus,
  syllabusHtml: '<p>Welcome to <strong>calculus</strong></p>',
  modules: [
    {
      id: 'm1',
      name: 'Week 1',
      items: [
        { id: 'i1', title: 'Slides', type: 'File', contentId: '7', url: `${CANVAS}/m/1`, indent: 0 },
        { id: 'i2', title: 'Big video', type: 'File', contentId: '8', url: `${CANVAS}/m/2`, indent: 0 },
        { id: 'i3', title: 'Quiz 1', type: 'Quiz', contentId: null, url: `${CANVAS}/m/3`, indent: 1 },
        { id: 'i4', title: 'Readings', type: 'SubHeader', contentId: null, url: null, indent: 0 },
      ],
    },
  ],
  assignments: [
    { id: 'a1', name: 'Homework 1', descriptionHtml: '<p>Do it</p>', dueAt: '2027-01-15T18:00:00Z', points: 10, url: `${CANVAS}/a/1` },
    { id: 'a2', name: 'Extra credit', descriptionHtml: null, dueAt: null, points: null, url: `${CANVAS}/a/2` },
  ],
  pages: [],
  announcements: [{ id: 'n1', title: 'No class Friday', bodyHtml: '<p>Rest</p>', postedAt: '2026-12-01T10:00:00Z', url: `${CANVAS}/n/1` }],
  files: [
    { id: 'f7', canvasId: '7', name: 'Slides.pdf', contentType: 'application/pdf', size: 85423, stored: true, url: `${CANVAS}/courses/1/files/7` },
    { id: 'f8', canvasId: '8', name: 'Video.mp4', contentType: 'video/mp4', size: 200_000_000, stored: false, url: `${CANVAS}/courses/1/files/8` },
  ],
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
    'GET /api/canvas': { origin: null, latestSync: null, choices: [] },
    'GET /api/courses': [],
    'GET /api/courses/due-soon': [],
    ...answers,
  }
  document.cookie = 'XSRF-TOKEN=token'
  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    const request = `${init.method ?? 'GET'} ${url}`
    const body = typeof init.body === 'string' ? JSON.parse(init.body) : undefined
    requests.push({ request, body })
    if (!(request in all)) return Response.json({ detail: 'Not found' }, { status: 404 })
    const answer = all[request]
    const result = typeof answer === 'function' ? answer(body) : answer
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
