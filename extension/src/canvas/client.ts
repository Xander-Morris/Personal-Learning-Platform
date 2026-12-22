import type { Section } from './upload.ts'

export type CanvasProblem = 'logged-out' | 'refused' | 'not-found' | 'unreachable' | 'unexpected'

export class CanvasError extends Error {
  readonly reason: CanvasProblem

  constructor(reason: CanvasProblem) {
    super(`Canvas: ${reason}`)
    this.reason = reason
  }
}

/** `problem` says why a list is incomplete. */
export type CanvasList<T> = Section<T> & { problem?: CanvasProblem }

const MAX_REQUESTS = 4
const RETRY_DELAYS = [5000, 10000, 20000]
const RECONNECT_DELAYS = [1000, 3000]
// Canvas IDs can be too large for a JavaScript number, so ask for them as text.
const JSON_TYPES = 'application/json+canvas-string-ids, application/json'

const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms))

/** Reads Canvas with the login the browser already has. It never sends anything but GET requests. */
export class CanvasClient {
  readonly origin: string
  readonly #wait: (ms: number) => Promise<void>
  readonly #waiting: (() => void)[] = []
  #active = 0

  constructor(origin: string, wait = sleep) {
    this.origin = origin
    this.#wait = wait
  }

  async get<T>(path: string): Promise<T> {
    return (await this.#json<T>(this.#url(path))).data
  }

  /** Reads every page. Refusals make the list incomplete; a lost login or connection is thrown. */
  async list<T>(path: string): Promise<CanvasList<T>> {
    const items: T[] = []
    let url: string | undefined = this.#url(path)
    try {
      while (url) {
        // The login must never follow a link to another site.
        if (new URL(url).origin !== this.origin) throw new CanvasError('unexpected')
        const page: { data: T[]; next?: string } = await this.#json<T[]>(url)
        if (!Array.isArray(page.data)) throw new CanvasError('unexpected')
        items.push(...page.data)
        url = page.next
      }
      return { complete: true, items }
    } catch (error) {
      if (!(error instanceof CanvasError) || ['logged-out', 'unreachable'].includes(error.reason)) throw error
      return { complete: false, items, problem: error.reason }
    }
  }

  async download(url: string): Promise<Blob> {
    return this.#limited(async () => {
      const response = await this.#request(url)
      const { origin, pathname } = new URL(response.url || url)
      if (origin === this.origin && pathname.startsWith('/login')) throw new CanvasError('logged-out')
      return read(response.blob())
    })
  }

  #url(path: string) {
    return `${this.origin}/api/v1/${path}`
  }

  #json<T>(url: string): Promise<{ data: T; next?: string }> {
    return this.#limited(async () => {
      const response = await this.#request(url, { Accept: JSON_TYPES })
      const text = await read(response.text())
      if (response.headers.get('Content-Type')?.includes('text/html')) throw new CanvasError('logged-out')
      try {
        // Canvas can put this prefix in front of JSON it sends to a browser.
        const data = JSON.parse(text.replace(/^while\(1\);/, ''))
        const next = response.headers.get('Link')?.match(/<([^>]+)>\s*;\s*rel="next"/)?.[1]
        return { data, next }
      } catch {
        throw new CanvasError('unexpected')
      }
    })
  }

  async #request(url: string, headers: HeadersInit = {}): Promise<Response> {
    for (let attempt = 0; ; attempt++) {
      const response = await this.#connect(url, headers)
      if (response.ok) return response

      const body = await response.text().catch(() => '')
      const isTooFast = response.status === 429 || (response.status === 403 && body.includes('Rate Limit Exceeded'))
      if (isTooFast && attempt < RETRY_DELAYS.length) {
        await this.#wait(RETRY_DELAYS[attempt])
        continue
      }
      throw new CanvasError(problem(response.status, body))
    }
  }

  /** A long sync shouldn't lose a whole class to one dropped connection. */
  async #connect(url: string, headers: HeadersInit): Promise<Response> {
    for (const delay of RECONNECT_DELAYS) {
      const response = await fetch(url, { credentials: 'include', headers }).catch(() => null)
      if (response) return response
      await this.#wait(delay)
    }
    return read(fetch(url, { credentials: 'include', headers }))
  }

  async #limited<T>(task: () => Promise<T>): Promise<T> {
    if (this.#active >= MAX_REQUESTS) await new Promise<void>((resolve) => this.#waiting.push(resolve))
    else this.#active++
    try {
      return await task()
    } finally {
      // Hands its place to the next in line, or gives it up.
      const next = this.#waiting.shift()
      if (next) next()
      else this.#active--
    }
  }
}

function problem(status: number, body: string): CanvasProblem {
  // Canvas also answers 401 to a logged-in person who isn't allowed to see something.
  if (status === 401) return body.includes('"unauthorized"') ? 'refused' : 'logged-out'
  if (status === 403 || status === 429) return 'refused'
  return status === 404 ? 'not-found' : 'unexpected'
}

/** fetch throws a plain TypeError when the connection fails, at the start or partway through. */
async function read<T>(result: Promise<T>): Promise<T> {
  try {
    return await result
  } catch {
    throw new CanvasError('unreachable')
  }
}
