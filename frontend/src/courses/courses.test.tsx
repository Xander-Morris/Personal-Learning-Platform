import { fireEvent, screen, waitFor } from '@testing-library/react'
import { beforeEach, expect, test, vi } from 'vitest'
import { calculus, calculusDetail, CANVAS, CHROME, fakeBackend, fakeExtension, renderApp, sync, useBrowser } from '../test/fakes.tsx'

const backend = (more = {}) =>
  fakeBackend({
    'GET /api/canvas': { origin: CANVAS, latestSync: sync() },
    'GET /api/courses': [calculus],
    'GET /api/courses/c1': calculusDetail,
    ...more,
  })

beforeEach(() => {
  useBrowser(CHROME)
  fakeExtension((message) => (message.type === 'hello' ? { type: 'hello', version: '99.0.0', canvasOrigin: CANVAS } : null))
})

test('shows classes and what is due soon', async () => {
  backend({
    'GET /api/courses/due-soon': [
      { id: 'a1', courseId: 'c1', courseCode: 'MAT 265', name: 'Homework 4', dueAt: '2026-12-29T18:00:00Z', url: `${CANVAS}/a/1` },
    ],
  })
  renderApp()

  expect(await screen.findByRole('link', { name: /Calculus I/ })).toHaveAttribute('href', '/classes/c1')
  expect(await screen.findByRole('link', { name: 'Homework 4' })).toHaveAttribute('href', `${CANVAS}/a/1`)
})

test('says when nothing is due', async () => {
  backend()
  renderApp()

  expect(await screen.findByText('Nothing is due in the next two weeks.')).toBeInTheDocument()
})

test('opens a class on its modules, with files that download', async () => {
  backend()
  renderApp()
  fireEvent.click(await screen.findByRole('link', { name: /Calculus I/ }))

  expect(await screen.findByRole('heading', { name: 'Calculus I', level: 1 })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Slides' })).toHaveAttribute('href', '/api/courses/c1/files/f7')
  // Not stored here, so it leads to Canvas.
  expect(screen.getByRole('link', { name: 'Big video' })).toHaveAttribute('href', `${CANVAS}/m/2`)
  expect(screen.getByRole('link', { name: 'Quiz 1' })).toHaveAttribute('href', `${CANVAS}/m/3`)
  expect(screen.getByText('Readings')).toBeInTheDocument()
})

test('keeps its place when the page is opened by address', async () => {
  backend()
  renderApp('/classes/c1/assignments')

  expect(await screen.findByText('Homework 1')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: /Assignments/ })).toHaveAttribute('aria-current', 'page')
  expect(screen.getByText('No due date')).toBeInTheDocument()
  expect(screen.queryByText('Week 1')).not.toBeInTheDocument()
})

test('shows announcements, files and the syllabus', async () => {
  backend()
  renderApp('/classes/c1')

  fireEvent.click(await screen.findByRole('link', { name: /Announcements/ }))
  expect(await screen.findByText('No class Friday')).toBeInTheDocument()
  fireEvent.click(screen.getByRole('link', { name: /^Files/ }))
  expect(await screen.findByRole('link', { name: 'Slides.pdf' })).toHaveAttribute('href', '/api/courses/c1/files/f7')
  expect(screen.getByText('85 KB')).toBeInTheDocument()
  expect(screen.getByText('200 MB, only in Canvas')).toBeInTheDocument()
  fireEvent.click(screen.getByRole('link', { name: 'Syllabus' }))
  expect((await screen.findByText('calculus')).tagName).toBe('STRONG')
})

test('explains an empty section', async () => {
  backend()
  renderApp('/classes/c1/pages')

  expect(await screen.findByText(/Nothing was imported here/)).toBeInTheDocument()
})

test('says when a class does not exist', async () => {
  backend()
  renderApp('/classes/nope')

  expect(await screen.findByRole('heading', { name: 'Class not found' })).toBeInTheDocument()
})

test('removes a class after asking', async () => {
  const requests = backend({ 'DELETE /api/courses/c1': undefined })
  const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true)
  renderApp('/classes/c1')
  const remove = await screen.findByRole('button', { name: 'Remove class' })

  fireEvent.click(remove)
  expect(requests.some(({ request }) => request.startsWith('DELETE'))).toBe(false)
  fireEvent.click(remove)

  await waitFor(() => expect(requests.some(({ request }) => request === 'DELETE /api/courses/c1')).toBe(true))
  expect(confirm.mock.calls[0][0]).toContain('Canvas is not affected')
  expect(await screen.findByRole('heading', { name: 'Your classes' })).toBeInTheDocument()
})
