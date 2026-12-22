import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import { courseLabel } from '../format.ts'
import { calculus, CANVAS, fakeBackend, fakeExtension, homework, reading, renderApp, today } from '../test/fakes.tsx'
import { pageList } from './pageList.ts'

const recursion = { topicId: 't2', name: 'Recursion', courseCode: 'CSE 101', reason: 'New this week, and Lab 6 uses it.' }
const limits = { topicId: 't3', name: 'Limits', courseCode: 'MAT 265', reason: 'You scored 6/10 on Quiz 2.' }
const connected = { origin: CANVAS, latestSync: null, choices: [], cardHidden: false }

function open(answers: Record<string, unknown> = {}) {
  const requests = fakeBackend({ 'GET /api/canvas': connected, 'GET /api/today': today(), ...answers })
  fakeExtension(() => null)
  renderApp()
  return requests
}
const part = async (name: string) => within((await screen.findByRole('heading', { name })).closest('section')!)

test('shows what to do, learn and review, with reasons and links', async () => {
  open({ 'GET /api/today': today({ doNext: [homework], learn: [recursion], review: [limits] }) })

  const next = await part('Do next')
  expect(next.getByRole('link', { name: 'Homework 4' })).toHaveAttribute('href', `${CANVAS}/a/4`)
  expect(next.getByText(/MAT 265,/)).toBeInTheDocument()
  expect(next.getByText(/^due /)).toBeInTheDocument()
  expect(next.getByRole('link', { name: 'Chain rule' })).toHaveAttribute('href', '/topics/t1')
  expect(next.getByRole('link', { name: 'Lecture 9.pptx' })).toHaveAttribute('href', `${CANVAS}/f/9`)
  expect(next.getByText(/slides 12–14, 20/)).toBeInTheDocument()

  const learn = await part('Learn this week')
  expect(learn.getByRole('link', { name: 'Recursion' })).toHaveAttribute('href', '/topics/t2')
  expect(learn.getByText('New this week, and Lab 6 uses it.')).toBeInTheDocument()
  expect((await part('Review')).getByText('You scored 6/10 on Quiz 2.')).toBeInTheDocument()
  expect(screen.getByText(/Updated 5 minutes ago/)).toBeInTheDocument()
})

test('marks missing work', async () => {
  open({ 'GET /api/today': today({ doNext: [{ ...homework, missing: true, topics: [], startWith: null }] }) })
  expect((await part('Do next')).getByText(/Missing/)).toBeInTheDocument()
})

test('says why a part is empty', async () => {
  open()
  expect(await screen.findByText('Nothing due in the next 7 days.')).toBeInTheDocument()
  expect(screen.getByText('Nothing new this week.')).toBeInTheDocument()
  expect(screen.getByText('Nothing needs review right now.')).toBeInTheDocument()
})

test.each([
  ['I’ve done this', 'Homework 4', { assignmentId: 'a4' }],
  ['I know this', 'Limits', { topicId: 't3' }],
])('“%s” hides an item, and can be undone', async (button, name, body) => {
  let isHidden = false
  const requests = open({
    'GET /api/today': () => today(isHidden ? {} : { doNext: [homework], review: [limits] }),
    'POST /api/today/dismissals': () => ((isHidden = true), { id: 'd1' }),
    'DELETE /api/today/dismissals/d1': () => void (isHidden = false),
  })

  fireEvent.click(await screen.findByRole('button', { name: `${button}: ${name}` }))

  const undo = await screen.findByRole('button', { name: `Undo hiding ${name}` })
  await waitFor(() => expect(screen.queryByRole('link', { name })).not.toBeInTheDocument())
  expect(requests.find(({ request }) => request === 'POST /api/today/dismissals')?.body).toEqual(body)

  fireEvent.click(undo)
  expect(await screen.findByRole('link', { name })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: `Undo hiding ${name}` })).not.toBeInTheDocument()
})

test('says when an item could not be hidden', async () => {
  open({ 'GET /api/today': today({ doNext: [homework] }) })
  fireEvent.click(await screen.findByRole('button', { name: /I’ve done this/ }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Not found')
  expect(screen.getByRole('link', { name: 'Homework 4' })).toBeInTheDocument()
})

test('offers to connect Canvas, and remembers when you hide that', async () => {
  let cardHidden = false
  const requests = open({
    'GET /api/canvas': () => ({ ...connected, origin: null, cardHidden }),
    'GET /api/today': today({ updatedAt: null, hasCurrentClasses: false }),
    'PUT /api/canvas/card': () => void (cardHidden = true),
  })

  await screen.findByRole('heading', { name: 'Connect Canvas to get started' }, { timeout: 2500 })
  fireEvent.click(screen.getByRole('button', { name: 'Not now' }))

  expect(await screen.findByText(/nothing to suggest yet/)).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Connect Canvas to get started' })).not.toBeInTheDocument()
  expect(requests.find(({ request }) => request === 'PUT /api/canvas/card')?.body).toEqual({ hidden: true })
})

test('settings still offer Canvas after the card was hidden', async () => {
  fakeBackend({ 'GET /api/canvas': { ...connected, origin: null, cardHidden: true } })
  fakeExtension(() => null)
  renderApp('/settings')
  expect(await screen.findByRole('heading', { name: 'Connect Canvas to get started' }, { timeout: 2500 })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Not now' })).not.toBeInTheDocument()
})

test('says when no class is running', async () => {
  open({ 'GET /api/today': today({ hasCurrentClasses: false }) })
  const message = await screen.findByText(/None of your classes are running right now\./)
  expect(within(message).getByRole('link', { name: 'Settings' })).toHaveAttribute('href', '/settings')
  expect(screen.queryByRole('heading', { name: 'Do next' })).not.toBeInTheDocument()
})

test('says when Ollama is off, and can try again', async () => {
  let offline = true
  const requests = open({
    'GET /api/today': today({ doNext: [homework] }),
    'GET /api/reading': () => reading({ left: offline ? 12 : 0, offline }),
    'PUT /api/reading/paused': () => void (offline = false),
  })

  expect(await screen.findByText(/Topics aren’t being read, because Ollama isn’t running or can’t load the model/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Homework 4' })).toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'Try again' }))

  await waitFor(() => expect(screen.queryByText(/Ollama/)).not.toBeInTheDocument())
  expect(requests.find(({ request }) => request === 'PUT /api/reading/paused')?.body).toEqual({ paused: false })
})

test('pauses and continues reading', async () => {
  let paused = false
  open({
    'GET /api/reading': () => reading({ left: 1, paused }),
    'PUT /api/reading/paused': (body: unknown) => void (paused = (body as { paused: boolean }).paused),
  })

  expect(await screen.findByText(/1 item left/)).toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'Pause' }))
  fireEvent.click(await screen.findByRole('button', { name: 'Continue' }))
  expect(await screen.findByRole('button', { name: 'Pause' })).toBeInTheDocument()
})

test('settings list the files without text', async () => {
  fakeBackend({ 'GET /api/canvas': connected, 'GET /api/reading': reading({ skipped: ['Scan.pdf', 'Photo.png'] }) })
  fakeExtension(() => null)
  renderApp('/settings')
  expect(await screen.findByText('2 files have no text to read', {}, { timeout: 2500 })).toBeInTheDocument()
  expect(screen.getByText('Scan.pdf')).toBeInTheDocument()
})

test('no longer has class pages', async () => {
  fakeBackend()
  fakeExtension(() => null)
  renderApp('/classes/c1')
  expect(await screen.findByRole('heading', { name: 'Page not found' })).toBeInTheDocument()
})

test.each([
  ['2026FallB-X-MAT343-70922', 'MAT 343'], ['CSE 360', 'CSE 360'], ['mat265', 'mat265'], ['PHY 121L Lab', 'PHY 121L'], ['Orientation', 'Orientation'],
])('shortens the class code %s', (code, label) => expect(courseLabel(code)).toBe(label))

test.each([
  ['Notes.pdf', [3], 'page 3'], ['Notes.pdf', [1, 2, 3, 7], 'pages 1–3, 7'], ['Deck.PPTX', [4], 'slide 4'],
  ['Notes.pdf', [1, 3, 5, 7, 9], 'pages 1, 3, 5 and more'], ['Essay.docx', [1], null], ['Week 1', [1], null],
])('names the pages of %s %j', (title, pages, text) => expect(pageList(title, pages)).toBe(text))

test('says how many items could not be read', async () => {
  fakeBackend({ 'GET /api/canvas': connected, 'GET /api/reading': reading({ failed: 2 }) })
  fakeExtension(() => null)
  renderApp('/settings')
  expect(await screen.findByText(/2 items couldn’t be read/)).toBeInTheDocument()
  expect(screen.queryByText('Everything has been read.')).not.toBeInTheDocument()
})

test('shows an ended class as switched off, without the extension', async () => {
  fakeBackend({ 'GET /api/canvas': connected, 'GET /api/courses': [calculus, { ...calculus, id: 'c2', canvasId: '2', name: 'Physics I', current: false }] })
  fakeExtension(() => null)
  renderApp('/settings')
  expect(await screen.findByRole('checkbox', { name: 'Calculus I' }, { timeout: 3000 })).toBeChecked()
  expect(screen.getByRole('checkbox', { name: 'Physics I' })).not.toBeChecked()
})
