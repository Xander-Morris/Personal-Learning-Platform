import type { CourseUpload } from '../canvas/upload.ts'

export type Outcome = 'DONE' | 'LOGGED_OUT' | 'FAILED'

export interface SkippedPart {
  courseName: string
  part: string
  reason: string
}

export interface Progress {
  currentStep: string
  filesTotal: number
  filesDone: number
}

/** The site no longer accepts this sync's token: it ran out, or a newer sync replaced it. */
export class SyncEndedError extends Error {}

const RETRY_DELAYS = [1000, 5000, 15000]

const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms))

/** Sends what was read to our own site. The message of an error it throws is meant for people. */
export class Uploader {
  readonly #url: string
  readonly #token: string
  readonly #wait: (ms: number) => Promise<void>

  constructor(site: string, token: string, wait = sleep) {
    this.#url = `${site}/api/canvas/uploads`
    this.#token = token
    this.#wait = wait
  }

  /** Returns the Canvas IDs of the files the site doesn't have yet. */
  async course(canvasId: string, course: CourseUpload): Promise<string[]> {
    const response = await this.#sendJson('PUT', `/courses/${canvasId}`, course)
    return (await response.json()).filesNeeded
  }

  async file(canvasCourseId: string, canvasFileId: string, contents: Blob) {
    await this.#send('PUT', `/files/${canvasCourseId}/${canvasFileId}`, contents, 'application/octet-stream')
  }

  async progress(progress: Progress) {
    await this.#sendJson('PUT', '/progress', progress)
  }

  async finish(outcome: Outcome, skipped: SkippedPart[]) {
    await this.#sendJson('POST', '/finish', { outcome, skipped })
  }

  #sendJson(method: string, path: string, body: object) {
    return this.#send(method, path, JSON.stringify(body), 'application/json')
  }

  async #send(method: string, path: string, body: BodyInit, contentType: string): Promise<Response> {
    for (let attempt = 0; ; attempt++) {
      const response = await fetch(this.#url + path, {
        method,
        body,
        // The token is all the site needs, so leave the login cookie out.
        credentials: 'omit',
        headers: { Authorization: `Bearer ${this.#token}`, 'Content-Type': contentType },
      }).catch(() => null)

      if (response?.ok) return response
      if (response?.status === 401) throw new SyncEndedError()
      if (response?.status === 413) throw new Error('Larger than 100 MB')
      const mayRecover = !response || response.status >= 500
      if (!mayRecover || attempt >= RETRY_DELAYS.length) throw new Error('This site could not save it')
      await this.#wait(RETRY_DELAYS[attempt])
    }
  }
}
