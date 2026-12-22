import { ApiError, request } from './client.ts'

export interface Tip {
  id: string
  text: string
  topics: { id: string; name: string }[]
  /** Whether the model has looked for its topics. It may have found none. */
  matched: boolean
  sorted: boolean
}

export interface Topic {
  id: string
  name: string
  courseCode: string
  summary: string
  explanation: string | null
  /** The material or your tips have changed since it was written. */
  explanationOutdated: boolean
  sources: { title: string; pages: number[]; url: string }[]
  /** Work that isn't due yet. */
  work: { id: string; name: string; dueAt: string; url: string }[]
  tips: Tip[]
}

/** Null when the topic is gone, or belongs to someone else. */
export async function fetchTopic(id: string): Promise<Topic | null> {
  try {
    return await (await request('GET', `/api/topics/${encodeURIComponent(id)}`)).json()
  } catch (error) {
    // An address that isn't a valid ID answers 400.
    if (error instanceof ApiError && (error.status === 404 || error.status === 400)) return null
    throw error
  }
}

/** Takes some seconds when it has to be written. */
export async function writeExplanation(id: string): Promise<{ explanation: string }> {
  return (await request('POST', `/api/topics/${id}/explanation`)).json()
}

export async function fetchTips(): Promise<Tip[]> {
  return (await request('GET', '/api/tips')).json()
}

export async function addTip(tip: { text: string; topicId?: string }) {
  await request('POST', '/api/tips', tip)
}

export async function changeTip(id: string, change: { text: string } | { sorted: boolean }) {
  await request('PATCH', `/api/tips/${id}`, change)
}

export async function deleteTip(id: string) {
  await request('DELETE', `/api/tips/${id}`)
}
