import { ApiError, request } from './client.ts'

export interface CourseSummary {
  id: string
  canvasId: string
  name: string
  code: string
  termName: string | null
  canvasUrl: string
  syncedAt: string
}

export interface DueAssignment {
  id: string
  courseId: string
  courseCode: string
  name: string
  dueAt: string
  url: string
}

export interface ModuleItem {
  id: string
  title: string
  type: string
  contentId: string | null
  url: string | null
  indent: number
}

export interface CourseFile {
  id: string
  canvasId: string
  name: string
  contentType: string | null
  size: number
  /** False when only the details were imported. */
  stored: boolean
  url: string
}

/** The HTML in here has been cleaned by the backend, so it is safe to show. */
export interface Course extends Omit<CourseSummary, 'canvasId'> {
  syllabusHtml: string | null
  modules: { id: string; name: string; items: ModuleItem[] }[]
  assignments: {
    id: string
    name: string
    descriptionHtml: string | null
    dueAt: string | null
    points: number | null
    url: string
  }[]
  pages: { id: string; title: string; bodyHtml: string | null; url: string }[]
  announcements: { id: string; title: string; bodyHtml: string | null; postedAt: string | null; url: string }[]
  files: CourseFile[]
}

export async function fetchCourses(): Promise<CourseSummary[]> {
  return (await request('GET', '/api/courses')).json()
}

export async function fetchDueSoon(): Promise<DueAssignment[]> {
  return (await request('GET', '/api/courses/due-soon')).json()
}

/** Null when the class doesn't exist, or belongs to someone else. */
export async function fetchCourse(id: string): Promise<Course | null> {
  try {
    return await (await request('GET', `/api/courses/${encodeURIComponent(id)}`)).json()
  } catch (error) {
    // An address that isn't a valid ID answers 400.
    if (error instanceof ApiError && (error.status === 404 || error.status === 400)) return null
    throw error
  }
}

export async function removeCourse(id: string) {
  await request('DELETE', `/api/courses/${id}`)
}

export function fileDownloadUrl(courseId: string, fileId: string) {
  return `/api/courses/${courseId}/files/${fileId}`
}
