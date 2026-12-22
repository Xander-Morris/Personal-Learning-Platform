import { vi } from 'vitest'

export const CANVAS = 'https://canvas.example.edu'

type Answer = unknown | (() => Response)

/** Answers fetch from a table of paths. A plain value becomes JSON, and an unknown path is refused. */
export function fakeCanvas(answers: Record<string, Answer>) {
  const requests: { url: string; init: RequestInit }[] = []
  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    requests.push({ url, init })
    const path = url.replace(`${CANVAS}/api/v1/`, '')
    // Tests name only the path unless the query matters to them.
    const answer = answers[path] ?? answers[path.split('?')[0]]
    if (answer === undefined) return new Response('{}', { status: 404 })
    return typeof answer === 'function' ? (answer as () => Response)() : Response.json(answer)
  })
  return requests
}

export const refused = (status = 403) => () => Response.json({ status: 'unauthorized' }, { status })
export const loggedOut = () => Response.json({ status: 'unauthenticated' }, { status: 401 })
export const tooFast = () => new Response('403 Forbidden (Rate Limit Exceeded)', { status: 403 })
