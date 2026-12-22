import { request } from './client.ts'

/** How far the local model is with reading class material. */
export interface Reading {
  left: number
  /** Items that gave no usable answer. */
  failed: number
  /** Names of files without text, such as pictures. */
  skipped: string[]
  paused: boolean
  /** Ollama can't be reached. */
  offline: boolean
}

export async function fetchReading(): Promise<Reading> {
  return (await request('GET', '/api/reading')).json()
}

/** Setting it to false also makes the backend try again when Ollama was off. */
export async function setReadingPaused(paused: boolean) {
  await request('PUT', '/api/reading/paused', { paused })
}
