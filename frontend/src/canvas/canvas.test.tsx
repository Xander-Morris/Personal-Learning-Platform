import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, expect, test, vi } from 'vitest'
import type { CourseChoice, FromExtension, ToExtension } from '../../../shared/extension-messages.ts'
import { calculus, CANVAS, CHROME, fakeBackend, fakeExtension, homework, renderApp, sync, today, useBrowser } from '../test/fakes.tsx'
import { isOlder } from './extension.ts'

const choices: CourseChoice[] = [
  { canvasId: '1', name: 'Calculus I', code: 'MAT 265', termName: 'Spring 2027', current: true },
  { canvasId: '2', name: 'Physics I', code: 'PHY 121', termName: 'Spring 2027', current: true },
  { canvasId: '3', name: 'Composition', code: 'ENG 102', termName: 'Fall 2025', current: false },
]

function installed(more: Partial<Extract<FromExtension, { type: 'hello' }>> = {}, courses: FromExtension = { type: 'courses', courses: choices }) {
  return fakeExtension((message: ToExtension) => {
    if (message.type === 'hello') return { type: 'hello', version: '99.0.0', canvasOrigin: CANVAS, ...more }
    return message.type === 'list-courses' ? courses : { type: 'started' }
  })
}

// The page waits a second for the extension before it decides that it is missing.
const step = async (name: RegExp) =>
  within((await screen.findByRole('heading', { name }, { timeout: 2500 })).closest('li')!)

beforeEach(() => useBrowser(CHROME))

test('starts with getting the extension', async () => {
  fakeBackend()
  fakeExtension(() => null)
  renderApp()

  const first = await step(/Get the extension/)
  expect(await first.findByRole('link', { name: 'Download extension' }, { timeout: 2500 })).toHaveAttribute('href', '/canvas-extension.zip')
  expect((await step(/^Connect Canvas$/)).getByText('Waiting for step 1')).toBeInTheDocument()
})

test('moves on to connecting Canvas once the extension answers', async () => {
  fakeBackend()
  installed({ canvasOrigin: null })
  renderApp()

  expect(await (await step(/Get the extension/)).findByText('Done')).toBeInTheDocument()
  expect((await step(/^Connect Canvas$/)).getByText(/Use this Canvas/)).toBeInTheDocument()
})

test('notices the extension when you come back to the page', async () => {
  fakeBackend()
  fakeExtension(() => null)
  renderApp()
  await screen.findByRole('link', { name: 'Download extension' }, { timeout: 2500 })

  installed({ canvasOrigin: null })
  fireEvent(window, new Event('visibilitychange'))

  expect(await (await step(/Get the extension/)).findByText('Done')).toBeInTheDocument()
})

test('asks for an update when the extension is too old', async () => {
  fakeBackend()
  installed({ version: '0.0.1' })
  renderApp()

  expect(await screen.findByText(/older than this site/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Download extension' })).toBeInTheDocument()
})

test('compares versions by number', () => {
  expect(isOlder('1.9.0', '1.10.0')).toBe(true)
  expect(isOlder('1.10.0', '1.9.0')).toBe(false)
  expect(isOlder('1.0.0', '1.0.0')).toBe(false)
})

test.each([
  ['Firefox', 'Mozilla/5.0 (Windows NT 10.0; rv:140.0) Gecko/20100101 Firefox/140.0'],
  ['a phone', 'Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/140.0.0.0 Mobile Safari/537.36'],
])('explains that %s cannot run the extension', async (_, userAgent) => {
  useBrowser(userAgent)
  fakeBackend()
  fakeExtension(() => null)
  renderApp()

  expect(await screen.findByText(/Open this site in Chrome or Edge on a computer/, {}, { timeout: 2500 })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Download extension' })).not.toBeInTheDocument()
})

const minutesAgo = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString()

/** A backend whose latest sync started this long ago, and an installed extension. */
function visit(minutes: number | null, more: Record<string, unknown> = {}, courses?: FromExtension) {
  const latestSync = minutes === null ? null : sync({ startedAt: minutesAgo(minutes), finishedAt: minutesAgo(minutes) })
  const requests = fakeBackend({
    'GET /api/canvas': { origin: CANVAS, latestSync, choices: [] },
    'GET /api/courses': [calculus],
    'POST /api/canvas/syncs': { id: 's2', token: 'secret', expiresAt: '' },
    ...more,
  })
  const messages = installed({}, courses)
  renderApp()
  const started = () => messages.filter((message) => message.type === 'start-sync')
  return { requests, messages, started }
}
const settled = () => new Promise((resolve) => setTimeout(resolve, 100))

test('reads the current classes by itself on the first visit', async () => {
  const { requests, started } = visit(null)

  await waitFor(() =>
    expect(started()).toEqual([
      { type: 'start-sync', token: 'secret', courses: [{ canvasId: '1', name: 'Calculus I' }, { canvasId: '2', name: 'Physics I' }] },
    ]),
  )
  expect(requests.find(({ request }) => request === 'POST /api/canvas/syncs')?.body).toEqual({ canvasOrigin: CANVAS, courseIds: ['1', '2'] })
})

test('reads again after an hour', async () => {
  const { started } = visit(61)
  await waitFor(() => expect(started()).toHaveLength(1))
})

test('waits for an hour, unless you press Refresh', async () => {
  const { started } = visit(59)

  const refresh = await screen.findByRole('button', { name: 'Refresh' })
  await settled()
  expect(started()).toHaveLength(0)

  fireEvent.click(refresh)
  await waitFor(() => expect(started()).toHaveLength(1))
})

test('follows your own choice of classes', async () => {
  const choice = (canvasId: string, included: boolean) => ({ canvasOrigin: CANVAS, canvasId, included })
  const { started } = visit(null, {
    'GET /api/canvas': { origin: CANVAS, latestSync: null, choices: [choice('1', false), choice('3', true), { ...choice('2', false), canvasOrigin: 'https://other.example.edu' }] },
  })

  await waitFor(() => expect(started()).toHaveLength(1))
  expect(started()[0]).toMatchObject({ courses: [{ canvasId: '2' }, { canvasId: '3' }] })
})

test('starts nothing when no class is running', async () => {
  const { started, messages } = visit(null, {}, { type: 'courses', courses: choices.map((course) => ({ ...course, current: false })) })

  await waitFor(() => expect(messages.some(({ type }) => type === 'list-courses')).toBe(true))
  await settled()
  expect(started()).toHaveLength(0)
})

test('does not start a second sync beside a running one', async () => {
  const { started } = visit(null, { 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ status: 'RUNNING', startedAt: minutesAgo(61) }), choices: [] } })

  await screen.findByText('Starting')
  await settled()
  expect(started()).toHaveLength(0)
})

test('starts nothing while another tab is starting', async () => {
  vi.spyOn(navigator.locks, 'request').mockImplementation((async (_name: string, _options: unknown, run: (lock: null) => unknown) => run(null)) as never)
  const { started } = visit(null)

  await screen.findByRole('button', { name: 'Refresh' })
  await settled()
  expect(started()).toHaveLength(0)
})

test('looks again before starting, because another tab may just have finished', async () => {
  let asked = 0
  const { started } = visit(null, {
    'GET /api/canvas': () => ({ origin: CANVAS, latestSync: asked++ === 0 ? null : sync({ startedAt: minutesAgo(0) }), choices: [] }),
  })

  await waitFor(() => expect(asked).toBeGreaterThan(1))
  await settled()
  expect(started()).toHaveLength(0)
})

test('keeps the page when you are logged out of Canvas', async () => {
  visit(61, {}, { type: 'error', reason: 'logged-out' })

  expect(await screen.findByText(/You’re logged out of Canvas/)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Refresh' })).toBeInTheDocument()
})

test('follows a running sync until it is done, then shows what to do', async () => {
  let done = false
  fakeBackend({
    'GET /api/canvas': () => ({
      origin: CANVAS,
      latestSync: done
        ? sync()
        : sync({ status: 'RUNNING', currentStep: 'Reading Calculus I', coursesTotal: 2, coursesDone: 1, filesTotal: 40, filesDone: 3 }),
    }),
    'GET /api/today': () => today(done ? { doNext: [homework] } : { hasCurrentClasses: false }),
  })
  installed()
  renderApp()

  expect(await screen.findByText('Reading Calculus I')).toBeInTheDocument()
  expect(screen.getByText('1 of 2 classes, 3 of 40 files')).toBeInTheDocument()
  done = true

  expect(await screen.findByRole('link', { name: 'Homework 4' }, { timeout: 4000 })).toBeInTheDocument()
  expect(screen.queryByText('Reading Calculus I')).not.toBeInTheDocument()
})

test('can start again when a sync is stuck', async () => {
  const { started } = visit(null, { 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ status: 'RUNNING', startedAt: minutesAgo(5) }), choices: [] } })

  fireEvent.click(await screen.findByRole('button', { name: 'Start again' }))

  await waitFor(() => expect(started()).toHaveLength(1))
})

test('ends a sync that the extension did not start, and says why', async () => {
  let status: 'RUNNING' | 'FAILED' | null = null
  const requests = fakeBackend({
    'GET /api/canvas': () => ({ origin: CANVAS, latestSync: status && sync({ status, startedAt: minutesAgo(0) }), choices: [] }),
    'POST /api/canvas/syncs': () => {
      status = 'RUNNING'
      return { id: 's1', token: 'secret', expiresAt: '' }
    },
    'POST /api/canvas/uploads/finish': () => void (status = 'FAILED'),
  })
  fakeExtension((message) => {
    if (message.type === 'hello') return { type: 'hello', version: '99.0.0', canvasOrigin: CANVAS }
    return message.type === 'list-courses' ? { type: 'courses', courses: choices } : { type: 'error', reason: 'no-canvas' }
  })
  renderApp()

  expect(await screen.findByText(/choose “Use this Canvas”/)).toBeInTheDocument()
  await waitFor(() => expect(requests.find(({ request }) => request.endsWith('/finish'))?.body).toEqual({ outcome: 'FAILED', skipped: [] }))
})

test('settings switch a class on and off, and remove what was imported', async () => {
  const requests = fakeBackend({
    'GET /api/canvas': { origin: CANVAS, latestSync: sync({ startedAt: minutesAgo(1) }), choices: [{ canvasOrigin: CANVAS, canvasId: '3', included: true }] },
    'GET /api/courses': [calculus],
    'PUT /api/canvas/choices/2': undefined,
    'DELETE /api/courses/c1': undefined,
  })
  installed()
  renderApp('/settings')

  expect(await screen.findByRole('checkbox', { name: /Calculus I/ })).toBeChecked()
  expect(screen.getByRole('checkbox', { name: /Composition/ })).toBeChecked()
  fireEvent.click(screen.getByRole('checkbox', { name: /Physics I/ }))
  await waitFor(() => expect(requests.find(({ request }) => request === 'PUT /api/canvas/choices/2')?.body).toEqual({ canvasOrigin: CANVAS, included: false }))

  expect(screen.queryByRole('button', { name: 'Remove Physics I' })).not.toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'Remove Calculus I' }))
  fireEvent.click(screen.getByRole('button', { name: 'Yes, remove it' }))
  await waitFor(() => expect(requests.some(({ request }) => request === 'DELETE /api/courses/c1')).toBe(true))
})

test('does not claim that everything else arrived when a sync was cut short', async () => {
  const skipped = [{ courseName: 'Calculus I', part: 'Old exam.pdf', reason: 'Locked in Canvas' }]
  fakeBackend({ 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ status: 'LOGGED_OUT', skipped }), choices: [] }, 'GET /api/courses': [calculus] })
  installed()
  renderApp()

  expect(await screen.findByText('1 thing was skipped')).toBeInTheDocument()
  expect(screen.queryByText(/Everything else was imported/)).not.toBeInTheDocument()
})

test('lists what was skipped by class', async () => {
  const skipped = [
    { courseName: 'Calculus I', part: 'Old exam.pdf', reason: 'Locked in Canvas' },
    { courseName: 'Calculus I', part: 'Lecture.mp4', reason: 'Larger than 100 MB' },
  ]
  fakeBackend({ 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ skipped }), choices: [] }, 'GET /api/courses': [calculus] })
  installed()
  renderApp()

  expect(await screen.findByText('2 things were skipped')).toBeInTheDocument()
  expect(screen.getByText('Old exam.pdf: Locked in Canvas')).toBeInTheDocument()
})

test.each([
  ['LOGGED_OUT', 'You’re logged out of Canvas. Log in there, then press Refresh.'],
  ['EXPIRED', 'Reading Canvas took too long and stopped. Press Refresh to get the rest.'],
  ['REPLACED', 'A newer refresh took over.'],
  ['FAILED', 'Reading Canvas stopped because of a problem. What arrived was kept.'],
] as const)('explains a sync that ended as %s', async (status, message) => {
  fakeBackend({ 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ status }), choices: [] }, 'GET /api/courses': [calculus] })
  installed()
  renderApp()

  expect(await screen.findByText(message)).toBeInTheDocument()
})
