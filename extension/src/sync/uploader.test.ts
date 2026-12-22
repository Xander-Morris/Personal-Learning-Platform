import { afterEach, expect, test, vi } from 'vitest'
import type { CourseUpload } from '../canvas/upload.ts'
import { SyncEndedError, Uploader } from './uploader.ts'

const course = { name: 'Calculus' } as CourseUpload

function backend(...answers: (Response | Error)[]) {
  const requests: { url: string; init: RequestInit }[] = []
  vi.stubGlobal('fetch', async (url: string, init: RequestInit) => {
    requests.push({ url, init })
    const answer = answers.length > 1 ? answers.shift()! : answers[0]
    if (answer instanceof Error) throw answer
    return answer
  })
  return requests
}

const uploader = (waits: number[] = []) =>
  new Uploader('http://localhost:5173', 'secret', async (ms) => void waits.push(ms))

afterEach(() => vi.unstubAllGlobals())

test('sends the token and no cookies', async () => {
  const requests = backend(Response.json({ filesNeeded: ['7'] }))

  expect(await uploader().course('1', course)).toEqual(['7'])

  const [{ url, init }] = requests
  expect(url).toBe('http://localhost:5173/api/canvas/uploads/courses/1')
  expect(init.method).toBe('PUT')
  expect(init.credentials).toBe('omit')
  expect(new Headers(init.headers).get('Authorization')).toBe('Bearer secret')
  expect(JSON.parse(init.body as string)).toEqual(course)
})

test('tries again when the site is briefly unavailable', async () => {
  const waits: number[] = []
  backend(new TypeError('Failed to fetch'), new Response(null, { status: 502 }), new Response(null, { status: 204 }))

  await uploader(waits).file('1', '7', new Blob(['x']))

  expect(waits).toEqual([1000, 5000])
})

test('gives up with a reason a person can read', async () => {
  backend(new Response(null, { status: 502 }))
  await expect(uploader().file('1', '7', new Blob(['x']))).rejects.toThrow('This site could not save it')

  backend(new Response(null, { status: 413 }))
  await expect(uploader().file('1', '7', new Blob(['x']))).rejects.toThrow('Larger than 100 MB')
})

test('recognizes that the sync has ended', async () => {
  backend(new Response(null, { status: 401 }))

  await expect(uploader().finish('DONE', [])).rejects.toBeInstanceOf(SyncEndedError)
})
