import { CanvasError } from '../canvas/client.ts'
import { describeProblem, type CourseReading } from '../canvas/reader.ts'
import type { CourseUpload } from '../canvas/upload.ts'
import { SyncEndedError, type Outcome, type Progress, type SkippedPart } from './uploader.ts'

const FILES_AT_ONCE = 3

interface WaitingFile {
  courseId: string
  courseName: string
  fileId: string
  name: string
  url: string
}

/** What is left to do. It is saved after every step, because the browser can stop an extension at any time. */
export interface SyncState {
  token: string
  canvasOrigin: string
  courses: { canvasId: string; name: string }[]
  files: WaitingFile[]
  coursesRead: number
  filesTotal: number
  filesDone: number
  skipped: SkippedPart[]
}

/** Everything outside this file that a sync touches, so tests can replace it. */
export interface SyncTools {
  load(): Promise<SyncState | null>
  save(state: SyncState | null): Promise<void>
  readCourse(canvasId: string): Promise<CourseReading>
  download(url: string): Promise<Blob>
  uploadCourse(canvasId: string, course: CourseUpload): Promise<string[]>
  uploadFile(canvasCourseId: string, canvasFileId: string, contents: Blob): Promise<void>
  reportProgress(progress: Progress): Promise<void>
  finish(outcome: Outcome, skipped: SkippedPart[]): Promise<void>
}

export function newSync(token: string, canvasOrigin: string, courses: SyncState['courses']): SyncState {
  return { token, canvasOrigin, courses, files: [], coursesRead: 0, filesTotal: 0, filesDone: 0, skipped: [] }
}

/** Runs the saved sync to its end, or continues one that was interrupted. */
export async function runSync(tools: SyncTools): Promise<void> {
  const state = await tools.load()
  if (!state) return

  try {
    await finish(tools, state, await work(tools, state))
  } catch (error) {
    if (!(error instanceof SyncEndedError)) throw error
  } finally {
    // A newer sync may have started meanwhile. Its state must stay.
    if ((await tools.load())?.token === state.token) await tools.save(null)
  }
}

async function work(tools: SyncTools, state: SyncState): Promise<Outcome> {
  try {
    while (state.courses.length > 0) await syncCourse(tools, state)
    await report(tools, state, 'Downloading files')
    const queue = [...state.files]
    await Promise.all(Array.from({ length: FILES_AT_ONCE }, () => syncFiles(tools, state, queue)))
    return state.coursesRead > 0 ? 'DONE' : 'FAILED'
  } catch (error) {
    if (error instanceof SyncEndedError) throw error
    return error instanceof CanvasError && error.reason === 'logged-out' ? 'LOGGED_OUT' : 'FAILED'
  }
}

async function syncCourse(tools: SyncTools, state: SyncState) {
  const { canvasId, name } = state.courses[0]
  await report(tools, state, `Reading ${name}`)
  try {
    const { upload, downloads, skipped } = await tools.readCourse(canvasId)
    const needed = await tools.uploadCourse(canvasId, upload)

    const names = new Map(upload.files.items.map((file) => [file.canvasId, file.name]))
    const files = needed
      .filter((fileId) => downloads[fileId])
      .map((fileId) => ({
        courseId: canvasId,
        courseName: upload.name,
        fileId,
        name: names.get(fileId) ?? fileId,
        url: downloads[fileId],
      }))
    state.files.push(...files)
    state.filesTotal += files.length
    state.coursesRead++
    state.skipped.push(...skipped.map((part) => ({ courseName: upload.name, ...part })))
  } catch (error) {
    skipOrStop(error, state, name, 'The whole class')
  }
  state.courses.shift()
  await save(tools, state)
}

/** Several of these run at once and share one queue. */
async function syncFiles(tools: SyncTools, state: SyncState, queue: WaitingFile[]) {
  for (let file = queue.shift(); file; file = queue.shift()) {
    const { courseId, courseName, fileId, name, url } = file
    try {
      await tools.uploadFile(courseId, fileId, await tools.download(url))
    } catch (error) {
      skipOrStop(error, state, courseName, name)
    }
    state.files = state.files.filter((other) => other !== file)
    state.filesDone++
    await save(tools, state)
    await report(tools, state, 'Downloading files')
  }
}

/** Most problems affect one thing. A lost login or an ended sync affects everything that is left. */
function skipOrStop(error: unknown, state: SyncState, courseName: string, part: string) {
  if (error instanceof SyncEndedError) throw error
  if (error instanceof CanvasError) {
    if (error.reason === 'logged-out') throw error
    state.skipped.push({ courseName, part, reason: describeProblem(error) })
  } else {
    state.skipped.push({ courseName, part, reason: error instanceof Error ? error.message : describeProblem(error) })
  }
}

async function save(tools: SyncTools, state: SyncState) {
  if ((await tools.load())?.token !== state.token) throw new SyncEndedError()
  await tools.save(state)
}

async function report(tools: SyncTools, state: SyncState, currentStep: string) {
  try {
    await tools.reportProgress({
      currentStep: currentStep.slice(0, 300),
      filesTotal: state.filesTotal,
      filesDone: state.filesDone,
    })
  } catch (error) {
    // Progress is only for show, unless it tells us to stop.
    if (error instanceof SyncEndedError) throw error
  }
}

async function finish(tools: SyncTools, state: SyncState, outcome: Outcome) {
  // The same limits as in SkippedPart.java and FinishRequest.java.
  const skipped = state.skipped.slice(0, 5000).map((item) => ({
    courseName: item.courseName.slice(0, 500),
    part: item.part.slice(0, 500),
    reason: item.reason.slice(0, 500),
  }))
  await tools.finish(outcome, skipped)
}
