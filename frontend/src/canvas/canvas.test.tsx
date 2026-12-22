import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, expect, test } from 'vitest'
import type { CourseChoice, FromExtension, ToExtension } from '../../../shared/extension-messages.ts'
import { calculus, CANVAS, CHROME, fakeBackend, fakeExtension, renderApp, sync, useBrowser } from '../test/fakes.tsx'
import { isOlder } from './extension.ts'

const choices: CourseChoice[] = [
  { canvasId: '1', name: 'Calculus I', code: 'MAT 265', termName: 'Spring 2027', suggested: true },
  { canvasId: '2', name: 'Physics I', code: 'PHY 121', termName: 'Spring 2027', suggested: true },
  { canvasId: '3', name: 'Composition', code: 'ENG 102', termName: 'Fall 2025', suggested: false },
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
  expect((await step(/Connect Canvas/)).getByText('Waiting for step 1')).toBeInTheDocument()
  expect((await step(/Choose classes and sync/)).getByText('Waiting for step 2')).toBeInTheDocument()
})

test('moves on to connecting Canvas once the extension answers', async () => {
  fakeBackend()
  installed({ canvasOrigin: null })
  renderApp()

  expect(await (await step(/Get the extension/)).findByText('Done')).toBeInTheDocument()
  expect((await step(/Connect Canvas/)).getByText(/Use this Canvas/)).toBeInTheDocument()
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

test('ticks current classes and syncs the chosen ones', async () => {
  const requests = fakeBackend({ 'POST /api/canvas/syncs': { id: 's1', token: 'secret', expiresAt: '' } })
  const messages = installed()
  renderApp()

  expect(await screen.findByRole('checkbox', { name: /Calculus I/ })).toBeChecked()
  expect(screen.getByRole('checkbox', { name: /Physics I/ })).toBeChecked()
  expect(screen.getByRole('checkbox', { name: /Composition/ })).not.toBeChecked()
  fireEvent.click(screen.getByRole('checkbox', { name: /Physics I/ }))
  fireEvent.click(screen.getByRole('button', { name: 'Sync 1 class' }))

  await waitFor(() =>
    expect(messages).toContainEqual({ type: 'start-sync', token: 'secret', courses: [{ canvasId: '1', name: 'Calculus I' }] }),
  )
  expect(requests.find(({ request }) => request === 'POST /api/canvas/syncs')?.body).toEqual({ canvasOrigin: CANVAS, courseIds: ['1'] })
})

test('cannot sync nothing', async () => {
  fakeBackend()
  installed()
  renderApp()

  fireEvent.click(await screen.findByRole('checkbox', { name: /Calculus I/ }))
  fireEvent.click(screen.getByRole('checkbox', { name: /Physics I/ }))

  expect(screen.getByRole('button', { name: 'Sync 0 classes' })).toBeDisabled()
})

test('says when you need to log in to Canvas', async () => {
  fakeBackend()
  installed({}, { type: 'error', reason: 'logged-out' })
  renderApp()

  expect(await screen.findByRole('alert')).toHaveTextContent('You’re logged out of Canvas')
  expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
})

test('later, starts from the classes of the last sync', async () => {
  fakeBackend({ 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ courseIds: ['3'] }) }, 'GET /api/courses': [calculus] })
  installed()
  renderApp()

  fireEvent.click(await screen.findByRole('button', { name: 'Change classes' }))

  expect(await screen.findByRole('checkbox', { name: /Composition/ })).toBeChecked()
  expect(screen.getByRole('checkbox', { name: /Calculus I/ })).not.toBeChecked()
})

test('syncs the same classes again with one click', async () => {
  fakeBackend({
    'GET /api/canvas': { origin: CANVAS, latestSync: sync() },
    'GET /api/courses': [calculus],
    'POST /api/canvas/syncs': { id: 's2', token: 'again', expiresAt: '' },
  })
  const messages = installed()
  renderApp()

  expect(await screen.findByText('Synced 2 hours ago')).toBeInTheDocument()
  fireEvent.click(await screen.findByRole('button', { name: 'Sync now' }))

  await waitFor(() =>
    expect(messages).toContainEqual({ type: 'start-sync', token: 'again', courses: [{ canvasId: '1', name: 'Calculus I' }] }),
  )
})

test('keeps showing classes when the extension is gone', async () => {
  fakeBackend({ 'GET /api/canvas': { origin: CANVAS, latestSync: sync() }, 'GET /api/courses': [calculus] })
  fakeExtension(() => null)
  renderApp()

  expect(await screen.findByRole('link', { name: /Calculus I/ })).toBeInTheDocument()
  expect(await screen.findByText(/Reinstall the extension to sync again/, {}, { timeout: 2500 })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Sync now' })).not.toBeInTheDocument()
})

test('follows a running sync until it is done, then shows the classes', async () => {
  let done = false
  fakeBackend({
    'GET /api/canvas': () => ({
      origin: CANVAS,
      latestSync: done
        ? sync()
        : sync({ status: 'RUNNING', currentStep: 'Reading Calculus I', coursesTotal: 2, coursesDone: 1, filesTotal: 40, filesDone: 3 }),
    }),
    'GET /api/courses': () => (done ? [calculus] : []),
  })
  installed()
  renderApp()

  expect(await screen.findByText('Reading Calculus I')).toBeInTheDocument()
  expect(screen.getByText('1 of 2 classes, 3 of 40 files')).toBeInTheDocument()
  done = true

  expect(await screen.findByRole('link', { name: /Calculus I/ }, { timeout: 4000 })).toBeInTheDocument()
  expect(screen.queryByText('Reading Calculus I')).not.toBeInTheDocument()
})

test('can start again when a first sync is stuck', async () => {
  fakeBackend({ 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ status: 'RUNNING' }) } })
  installed()
  renderApp()

  fireEvent.click(await screen.findByRole('button', { name: 'Start again' }))

  expect(await screen.findByRole('checkbox', { name: /Calculus I/ })).toBeInTheDocument()
})

test('ends a sync that the extension did not start, and says why', async () => {
  let status: 'RUNNING' | 'FAILED' | null = null
  const requests = fakeBackend({
    'GET /api/canvas': () => ({ origin: CANVAS, latestSync: status && sync({ status }) }),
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

  fireEvent.click(await screen.findByRole('button', { name: 'Sync 2 classes' }))

  expect(await screen.findByRole('alert')).toHaveTextContent('Use this Canvas')
  await waitFor(() => expect(screen.getByText(/The sync stopped because of a problem/)).toBeInTheDocument())
  expect(requests.find(({ request }) => request.endsWith('/finish'))?.body).toEqual({ outcome: 'FAILED', skipped: [] })
})

test('does not claim that everything else arrived when a sync was cut short', async () => {
  const skipped = [{ courseName: 'Calculus I', part: 'Old exam.pdf', reason: 'Locked in Canvas' }]
  fakeBackend({ 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ status: 'LOGGED_OUT', skipped }) }, 'GET /api/courses': [calculus] })
  installed()
  renderApp()

  expect(await screen.findByText('1 thing was skipped')).toBeInTheDocument()
  expect(screen.queryByText(/Everything else was imported/)).not.toBeInTheDocument()
})

test('offers no repeat when every chosen class was removed', async () => {
  fakeBackend({ 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ courseIds: [] }) }, 'GET /api/courses': [calculus] })
  installed()
  renderApp()

  expect(await screen.findByRole('button', { name: 'Change classes' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Sync now' })).not.toBeInTheDocument()
})

test('lists what was skipped by class', async () => {
  const skipped = [
    { courseName: 'Calculus I', part: 'Old exam.pdf', reason: 'Locked in Canvas' },
    { courseName: 'Calculus I', part: 'Lecture.mp4', reason: 'Larger than 100 MB' },
  ]
  fakeBackend({ 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ skipped }) }, 'GET /api/courses': [calculus] })
  installed()
  renderApp()

  expect(await screen.findByText('2 things were skipped')).toBeInTheDocument()
  expect(screen.getByText('Old exam.pdf: Locked in Canvas')).toBeInTheDocument()
})

test.each([
  ['LOGGED_OUT', 'You’re logged out of Canvas. Log in there, then sync again.'],
  ['EXPIRED', 'The sync took too long and stopped. Sync again to get the rest.'],
  ['REPLACED', 'A newer sync took over.'],
  ['FAILED', 'The sync stopped because of a problem. What arrived was kept.'],
] as const)('explains a sync that ended as %s', async (status, message) => {
  fakeBackend({ 'GET /api/canvas': { origin: CANVAS, latestSync: sync({ status }) }, 'GET /api/courses': [calculus] })
  installed()
  renderApp()

  expect(await screen.findByText(message)).toBeInTheDocument()
})
