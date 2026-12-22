import { request } from './client.ts'

export interface CourseSummary {
  id: string
  canvasId: string
  name: string
  code: string
  termName: string | null
  canvasUrl: string
  syncedAt: string
  /** Whether it gives suggestions now, by its dates or by your choice. */
  current: boolean
}

export async function fetchCourses(): Promise<CourseSummary[]> {
  return (await request('GET', '/api/courses')).json()
}

export async function removeCourse(id: string) {
  await request('DELETE', `/api/courses/${id}`)
}
