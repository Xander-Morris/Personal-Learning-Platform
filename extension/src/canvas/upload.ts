/**
 * What the backend accepts for one class. The same shape is in CourseUpload.java.
 * HTML is null when Canvas didn't show it, and the backend then keeps what it has. Empty text is ''.
 */

/** Complete means Canvas gave us the whole list, so the backend may delete anything missing from it. */
export interface Section<T> {
  complete: boolean
  items: T[]
}

export interface ModuleItemUpload {
  canvasId: string
  title: string
  type: string
  contentId: string | null
  url: string | null
  position: number
  indent: number
}

export interface ModuleUpload {
  canvasId: string
  name: string
  position: number
  itemsComplete: boolean
  items: ModuleItemUpload[]
}

export interface AssignmentUpload {
  canvasId: string
  name: string
  descriptionHtml: string | null
  dueAt: string | null
  points: number | null
  /** Null when nothing is graded yet, or when the teacher hides scores. */
  score: number | null
  submittedAt: string | null
  missing: boolean
  excused: boolean
  url: string
}

export interface PageUpload {
  canvasId: string
  title: string
  bodyHtml: string | null
  url: string
  updatedAt: string | null
}

export interface AnnouncementUpload {
  canvasId: string
  title: string
  bodyHtml: string | null
  postedAt: string | null
  url: string
}

export interface FileUpload {
  canvasId: string
  name: string
  contentType: string | null
  size: number
  updatedAt: string | null
  url: string
}

export interface CourseUpload {
  name: string
  code: string
  termName: string | null
  startsAt: string | null
  endsAt: string | null
  canvasUrl: string
  syllabusHtml: string | null
  modules: Section<ModuleUpload>
  assignments: Section<AssignmentUpload>
  pages: Section<PageUpload>
  announcements: Section<AnnouncementUpload>
  files: Section<FileUpload>
}
