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
}

export async function fetchCanvas(): Promise<Canvas> {
  return (await request('GET', '/api/canvas')).json()
}

/** Returns the token that lets the extension upload to this sync. */
export async function createSync(canvasOrigin: string, courseIds: string[]): Promise<{ token: string }> {
  return (await request('POST', '/api/canvas/syncs', { canvasOrigin, courseIds })).json()
}
