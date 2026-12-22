import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { expect, test } from 'vitest'
import { CANVAS, fakeBackend, fakeExtension, renderApp, today } from '../test/fakes.tsx'

const tip = { id: 'p1', text: 'I mix them up', topics: [{ id: 't1', name: 'Chain rule' }], matched: true, sorted: false }
const topic = {
  id: 't1', name: 'Chain rule', courseCode: 'MAT 265', summary: 'Differentiate nested functions.', explanation: 'Use <b>both</b> parts.',
  explanationOutdated: false, sources: [{ title: 'Lecture 9.pptx', pages: [12, 13], url: `${CANVAS}/f/9` }],
  work: [{ id: 'a4', name: 'Homework 4', dueAt: new Date(Date.now() + 86_400_000).toISOString(), url: `${CANVAS}/a/4` }], tips: [tip],
}

function open(answers: Record<string, unknown> = {}, path = '/topics/t1') {
  const requests = fakeBackend({ 'GET /api/topics/t1': topic, ...answers })
  fakeExtension(() => null)
  renderApp(path)
  return requests
}
const sent = (requests: ReturnType<typeof fakeBackend>, name: string) => requests.find(({ request }) => request === name)?.body

test('explains a topic in plain text, with its sources and work', async () => {
  const requests = open()

  expect(await screen.findByRole('heading', { name: 'Chain rule' })).toBeInTheDocument()
  expect(screen.getByText('Use <b>both</b> parts.')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Lecture 9.pptx' })).toHaveAttribute('href', `${CANVAS}/f/9`)
  expect(screen.getByText(/slides 12–13/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Homework 4' })).toHaveAttribute('href', `${CANVAS}/a/4`)
  expect(requests.some(({ request }) => request.startsWith('POST'))).toBe(false)
})

test('writes a missing explanation', async () => {
  let finish: (answer: unknown) => void = () => {}
  open({
    'GET /api/topics/t1': { ...topic, explanation: null },
    'POST /api/topics/t1/explanation': () => new Promise((resolve) => (finish = resolve)),
  })

  expect(await screen.findByText('Writing an explanation…')).toBeInTheDocument()
  expect(screen.getByText('Differentiate nested functions.')).toBeInTheDocument()
  finish({ explanation: 'Here it is.' })
  expect(await screen.findByText('Here it is.')).toBeInTheDocument()
  expect(screen.queryByText('Writing an explanation…')).not.toBeInTheDocument()
})

test('keeps the rest when an explanation cannot be written', async () => {
  open({
    'GET /api/topics/t1': { ...topic, explanation: null },
    'POST /api/topics/t1/explanation': () => Response.json({ detail: 'Ollama isn’t running.' }, { status: 503 }),
  })

  expect(await screen.findByText('Ollama isn’t running.')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Lecture 9.pptx' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
})

test('says when a topic does not exist', async () => {
  open({ 'GET /api/topics/t1': () => Response.json({ detail: 'Not found' }, { status: 404 }) })
  expect(await screen.findByText(/This topic no longer exists/)).toBeInTheDocument()
})

test('adds, edits, sorts and deletes a tip on a topic', async () => {
  const requests = open({ 'POST /api/tips': { id: 'p2' }, 'PATCH /api/tips/p1': undefined, 'DELETE /api/tips/p1': undefined })

  fireEvent.change(await screen.findByLabelText(/What do you find hard/), { target: { value: 'The inner part' } })
  fireEvent.click(screen.getByRole('button', { name: 'Add' }))
  await waitFor(() => expect(sent(requests, 'POST /api/tips')).toEqual({ text: 'The inner part', topicId: 't1' }))
  await waitFor(() => expect(screen.getByLabelText(/What do you find hard/)).toHaveValue(''))

  const item = within(screen.getByText('I mix them up').closest('li')!)
  fireEvent.click(item.getByRole('button', { name: 'Edit' }))
  fireEvent.change(item.getByLabelText('Your tip'), { target: { value: 'I still mix them up' } })
  fireEvent.click(item.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(sent(requests, 'PATCH /api/tips/p1')).toEqual({ text: 'I still mix them up' }))

  fireEvent.click(await item.findByRole('button', { name: 'I’ve sorted this' }))
  await waitFor(() => expect(requests.filter(({ request }) => request === 'PATCH /api/tips/p1').at(-1)?.body).toEqual({ sorted: true }))
  fireEvent.click(item.getByRole('button', { name: 'Delete' }))
  await waitFor(() => expect(requests.some(({ request }) => request === 'DELETE /api/tips/p1')).toBe(true))
})

test('tips on the Today page say which topics they match', async () => {
  const requests = open({
    'GET /api/today': today(),
    'GET /api/tips': [
      { ...tip, id: 'p3', text: 'New one', topics: [], matched: false },
      { ...tip, id: 'p4', text: 'Odd one', topics: [] },
      tip,
      { ...tip, id: 'p5', text: 'Done one', sorted: true },
    ],
    'POST /api/tips': { id: 'p6' },
  }, '/')

  expect(within((await screen.findByText('New one')).closest('li')!).getByText('Its topics haven’t been looked up yet.')).toBeInTheDocument()
  expect(within(screen.getByText('Odd one').closest('li')!).getByText('Not matched to a topic yet.')).toBeInTheDocument()
  expect(within(screen.getByText('I mix them up').closest('li')!).getByRole('link', { name: 'Chain rule' })).toHaveAttribute('href', '/topics/t1')
  expect(screen.queryByText('Done one')).not.toBeInTheDocument()

  fireEvent.change(screen.getByLabelText(/Finding something hard/), { target: { value: 'Recursion' } })
  fireEvent.click(screen.getByRole('button', { name: 'Add' }))
  await waitFor(() => expect(sent(requests, 'POST /api/tips')).toEqual({ text: 'Recursion' }))
})
