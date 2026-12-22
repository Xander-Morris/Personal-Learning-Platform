import { request } from './client.ts'

export interface WorkItem {
  assignmentId: string
  name: string
  courseCode: string
  dueAt: string
  url: string
  missing: boolean
  topics: { id: string; name: string }[]
  startWith: { title: string; pages: number[]; url: string } | null
}

export interface TopicItem {
  topicId: string
  name: string
  courseCode: string
  reason: string
}

export interface Today {
  /** Null when no class is running. */
  updatedAt: string | null
  hasCurrentClasses: boolean
  doNext: WorkItem[]
  learn: TopicItem[]
  review: TopicItem[]
}

export async function fetchToday(): Promise<Today> {
  return (await request('GET', '/api/today')).json()
}

/** Hides work that is done, or a topic that is known. The ID undoes it. */
export async function dismiss(item: { assignmentId: string } | { topicId: string }): Promise<{ id: string }> {
  return (await request('POST', '/api/today/dismissals', item)).json()
}

export async function undoDismissal(id: string) {
  await request('DELETE', `/api/today/dismissals/${id}`)
}
