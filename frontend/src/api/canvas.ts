import { request } from './client.ts'

export type SyncStatus = 'RUNNING' | 'DONE' | 'LOGGED_OUT' | 'FAILED' | 'REPLACED' | 'EXPIRED'

export interface CanvasSync {
  id: string
  status: SyncStatus
  /** The Canvas IDs of the classes that were chosen. */
  courseIds: string[]
  coursesTotal: number
  coursesDone: number
  filesTotal: number
  filesDone: number
  currentStep: string | null
  skipped: { courseName: string; part: string; reason: string }[]
  startedAt: string
  finishedAt: string | null
}

export interface Canvas {
  origin: string | null
  latestSync: CanvasSync | null
  /** Classes switched on or off by hand. */
  choices: { canvasOrigin: string; canvasId: string; included: boolean }[]
  /** Whether you chose not to be asked to connect Canvas. */
  cardHidden: boolean
}

export async function hideCanvasCard() {
  await request('PUT', '/api/canvas/card', { hidden: true })
}

export async function chooseClass(canvasOrigin: string, canvasId: string, included: boolean) {
  await request('PUT', `/api/canvas/choices/${encodeURIComponent(canvasId)}`, { canvasOrigin, included })
}

export async function fetchCanvas(): Promise<Canvas> {
  return (await request('GET', '/api/canvas')).json()
}

/** Ends a sync that the extension never started, so the page doesn't wait for it. */
export async function abandonSync(token: string) {
  await fetch('/api/canvas/uploads/finish', {
    method: 'POST',
    credentials: 'omit',
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ outcome: 'FAILED', skipped: [] }),
  }).catch(() => {})
}

/** Returns the token that lets the extension upload to this sync. */
export async function createSync(canvasOrigin: string, courseIds: string[]): Promise<{ token: string }> {
  return (await request('POST', '/api/canvas/syncs', { canvasOrigin, courseIds })).json()
}
