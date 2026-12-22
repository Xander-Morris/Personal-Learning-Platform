/** What the website and the extension say to each other. Both import this file, so they can't disagree. */

export interface CourseChoice {
  canvasId: string
  name: string
  code: string
  termName: string | null
  /** The class hasn't ended yet, so it is ticked at first. */
  suggested: boolean
}

export type ToExtension =
  | { type: 'hello' }
  | { type: 'list-courses' }
  | { type: 'start-sync'; token: string; courses: { canvasId: string; name: string }[] }

export type ExtensionProblem = 'logged-out' | 'no-canvas' | 'no-permission' | 'unreachable'

export type FromExtension =
  | { type: 'hello'; version: string; canvasOrigin: string | null }
  | { type: 'courses'; courses: CourseChoice[] }
  | { type: 'started' }
  | { type: 'error'; reason: ExtensionProblem }

/** How a message travels through window.postMessage. An answer repeats the id of its question. */
export type Envelope =
  | { source: 'learning-platform-site'; id: string; message: ToExtension }
  | { source: 'learning-platform-extension'; id: string; message: FromExtension }
