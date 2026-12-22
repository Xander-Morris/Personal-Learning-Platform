import { afterEach, expect, test, vi } from 'vitest'
import { CANVAS, fakeCanvas, loggedOut, refused, tooFast } from '../test/fakeCanvas.ts'
import { CanvasClient } from './client.ts'

const noWait = async () => {}
const client = (wait: (ms: number) => Promise<void> = noWait) => new CanvasClient(CANVAS, wait)

afterEach(() => vi.unstubAllGlobals())

test('reads JSON with and without the prefix Canvas adds for browsers', async () => {
  fakeCanvas({ plain: { id: '1' }, prefixed: () => new Response('while(1);{"id":"2"}') })

  expect(await client().get('plain')).toEqual({ id: '1' })
  expect(await client().get('prefixed')).toEqual({ id: '2' })
})

test('only reads, uses the existing login, and asks for IDs as text', async () => {
  const requests = fakeCanvas({ things: [], 'https://files.example.com/a': () => new Response('a') })

  await client().list('things')
  await client().download('https://files.example.com/a')

  for (const { init } of requests) {
    expect(init.method ?? 'GET').toBe('GET')
    expect(init.credentials).toBe('include')
  }
  expect(new Headers(requests[0].init.headers).get('Accept')).toContain('application/json+canvas-string-ids')
})

test('follows a long list to its end', async () => {
  const page = (id: string, next?: string) => () =>
    Response.json([{ id }], {
      headers: next ? { Link: `<${CANVAS}/api/v1/things?page=1>; rel="first", <${CANVAS}/api/v1/${next}>; rel="next"` } : {},
    })
  fakeCanvas({ things: page('1', 'things?page=2'), 'things?page=2': page('2', 'things?page=3'), 'things?page=3': page('3') })

  expect(await client().list('things')).toEqual({ complete: true, items: [{ id: '1' }, { id: '2' }, { id: '3' }] })
})

test('marks a list as incomplete when a later page fails', async () => {
  fakeCanvas({
    things: () => Response.json([1], { headers: { Link: `<${CANVAS}/api/v1/things?page=2>; rel="next"` } }),
    'things?page=2': refused(),
  })

  expect(await client().list('things')).toEqual({ complete: false, items: [1], problem: 'refused' })
})

test('does not follow a list to another site', async () => {
  const requests = fakeCanvas({
    things: () => Response.json([1], { headers: { Link: '<https://evil.example.com/>; rel="next"' } }),
  })

  expect(await client().list('things')).toEqual({ complete: false, items: [1], problem: 'unexpected' })
  expect(requests).toHaveLength(1)
})

test('recognizes a missing login, but not a mere refusal, as logged out', async () => {
  fakeCanvas({
    out: loggedOut,
    page: () => new Response('<html>Log in</html>', { headers: { 'Content-Type': 'text/html' } }),
    refused: refused(401),
  })

  await expect(client().get('out')).rejects.toMatchObject({ reason: 'logged-out' })
  await expect(client().get('page')).rejects.toMatchObject({ reason: 'logged-out' })
  await expect(client().list('out')).rejects.toMatchObject({ reason: 'logged-out' })
  await expect(client().get('refused')).rejects.toMatchObject({ reason: 'refused' })
  await expect(client().get('missing')).rejects.toMatchObject({ reason: 'not-found' })
})

test('says when Canvas cannot be reached', async () => {
  vi.stubGlobal('fetch', async () => {
    throw new TypeError('Failed to fetch')
  })

  await expect(client().get('x')).rejects.toMatchObject({ reason: 'unreachable' })
  await expect(client().list('x')).rejects.toMatchObject({ reason: 'unreachable' })
})

test('tries again after a dropped connection', async () => {
  const waits: number[] = []
  let calls = 0
  vi.stubGlobal('fetch', async () => {
    if (++calls < 3) throw new TypeError('Failed to fetch')
    return Response.json('ok')
  })

  expect(await client(async (ms) => void waits.push(ms)).get('x')).toBe('ok')
  expect(waits).toEqual([1000, 3000])
})

test('waits longer each time Canvas asks it to slow down', async () => {
  const waits: number[] = []
  const slow = client(async (ms) => void waits.push(ms))
  let calls = 0
  fakeCanvas({ busy: () => (++calls < 3 ? tooFast() : Response.json('ok')), stuck: () => new Response('', { status: 429 }) })

  expect(await slow.get('busy')).toBe('ok')
  expect(waits).toEqual([5000, 10000])

  waits.length = 0
  await expect(slow.get('stuck')).rejects.toMatchObject({ reason: 'refused' })
  expect(waits).toEqual([5000, 10000, 20000])
})

test('sends at most four requests at once', async () => {
  let active = 0
  let most = 0
  vi.stubGlobal('fetch', async () => {
    most = Math.max(most, ++active)
    await new Promise((resolve) => setTimeout(resolve, 1))
    active--
    return Response.json([])
  })
  const one = client()

  await Promise.all(Array.from({ length: 20 }, () => one.get('x')))

  expect(most).toBe(4)
})

test('does not mistake a login page for a downloaded file', async () => {
  const at = (url: string, type: string) => () =>
    Object.defineProperty(new Response('x', { headers: { 'Content-Type': type } }), 'url', { value: url })
  fakeCanvas({
    [`${CANVAS}/files/1/download`]: at(`${CANVAS}/login/ldap`, 'text/html'),
    [`${CANVAS}/files/2/download`]: at('https://files.example.com/page.html', 'text/html'),
  })

  await expect(client().download(`${CANVAS}/files/1/download`)).rejects.toMatchObject({ reason: 'logged-out' })
  expect(await (await client().download(`${CANVAS}/files/2/download`)).text()).toBe('x')
})
