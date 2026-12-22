/** A request the backend refused. `fields` maps an input's name to what is wrong with it. */
export class ApiError extends Error {
  readonly status: number
  readonly fields: Record<string, string>

  constructor(status: number, message: string, fields: Record<string, string> = {}) {
    super(message)
    this.status = status
    this.fields = fields
  }
}

const UNREACHABLE = 'Could not reach the server. Check that the backend is running, then try again.'

function csrfToken() {
  return document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1]
}

/** Plain objects are sent as JSON and URLSearchParams as a form. */
export async function request(method: string, path: string, body?: object): Promise<Response> {
  const headers = new Headers()
  if (method !== 'GET') {
    // Any response sets the cookie. Logging out clears it, so it can be missing here.
    if (!csrfToken()) await send('/api/users/me')
    headers.set('X-XSRF-TOKEN', csrfToken() ?? '')
  }

  const isForm = body instanceof URLSearchParams
  if (body && !isForm) headers.set('Content-Type', 'application/json')

  const response = await send(path, {
    method,
    headers,
    body: isForm ? body : body && JSON.stringify(body),
  })
  if (response.ok) return response

  const problem = await response.json().catch(() => null)
  throw new ApiError(
    response.status,
    problem?.detail ?? 'Something went wrong. Try again.',
    problem?.errors,
  )
}

async function send(path: string, init?: RequestInit) {
  const response = await fetch(path, init).catch(() => null)
  // Vite's proxy answers 502 (500 in some versions) when the backend is not running.
  // The backend itself answers 503 when the local model can't help, and says why.
  if (!response || (response.status >= 500 && response.status !== 503)) throw new ApiError(response?.status ?? 0, UNREACHABLE)
  return response
}
