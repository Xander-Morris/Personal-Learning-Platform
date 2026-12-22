import { expect, test } from 'vitest'
import { CanvasError } from '../canvas/client.ts'
import type { CourseReading } from '../canvas/reader.ts'
import { newSync, runSync, type SyncState, type SyncTools } from './runner.ts'
import { SyncEndedError } from './uploader.ts'

function reading(name: string, fileIds: string[]): CourseReading {
  return {
    upload: { name, files: { complete: false, items: fileIds.map((id) => ({ canvasId: id, name: `${id}.pdf` })) } },
    downloads: Object.fromEntries(fileIds.map((id) => [id, `https://canvas.example.edu/${id}`])),
    skipped: [],
  } as unknown as CourseReading
}

/** Runs against memory instead of Canvas, the backend and the browser. */
function setUp(readings: Record<string, CourseReading | Error>, more: Partial<SyncTools> = {}) {
  const log: string[] = []
  const saved: { state: SyncState | null } = {
    state: newSync('token', 'https://canvas.example.edu', Object.keys(readings).map((id) => ({ canvasId: id, name: `Class ${id}` }))),
  }
  const tools: SyncTools = {
    load: async () => structuredClone(saved.state),
    save: async (state) => void (saved.state = structuredClone(state)),
    readCourse: async (id) => {
      log.push(`read ${id}`)
      const result = readings[id]
      if (result instanceof Error) throw result
      return result
    },
    download: async (url) => {
      log.push(`download ${url.split('/').pop()}`)
      return new Blob(['x'])
    },
    uploadCourse: async (id, upload) => {
      log.push(`course ${id}`)
      return upload.files.items.map((file) => file.canvasId)
    },
    uploadFile: async (courseId, fileId) => void log.push(`file ${courseId}/${fileId}`),
    reportProgress: async () => {},
    finish: async (outcome, skipped) => void log.push(`${outcome} ${JSON.stringify(skipped)}`),
    ...more,
  }
  return { log, saved, tools }
}

test('uploads every class, then only the files that are needed', async () => {
  const { log, saved, tools } = setUp({ '1': reading('Calculus', ['10', '11']), '2': reading('Physics', []) })
  tools.uploadCourse = async (id) => {
    log.push(`course ${id}`)
    return id === '1' ? ['11', 'locked-so-not-downloadable'] : []
  }

  await runSync(tools)

  expect(log).toEqual(['read 1', 'course 1', 'read 2', 'course 2', 'download 11', 'file 1/11', 'DONE []'])
  expect(saved.state).toBeNull()
})

test('continues after an interruption without repeating finished work', async () => {
  const { log, tools } = setUp({ '1': reading('Calculus', ['10']), '2': reading('Physics', ['20']) })
  const upload = tools.uploadCourse
  tools.uploadCourse = async (id, course) => {
    // What it looks like when the browser stops the extension.
    if (id === '2') throw new Error('stopped')
    return upload(id, course)
  }
  const kill = { ...tools, finish: async () => {}, readCourse: async (id: string) => {
    if (id === '2') return new Promise<never>(() => {})
    return tools.readCourse(id)
  } }
  void runSync(kill)
  await new Promise((resolve) => setTimeout(resolve, 10))
  log.length = 0
  tools.uploadCourse = upload

  await runSync(tools)

  expect(log[0]).toBe('read 2')
  expect(log).not.toContain('read 1')
  expect(log).toEqual(expect.arrayContaining(['file 1/10', 'file 2/20', 'DONE []']))
})

test('skips a file that fails and carries on', async () => {
  const { log, tools } = setUp({ '1': reading('Calculus', ['10', '11']) })
  tools.download = async (url) => {
    if (url.endsWith('10')) throw new CanvasError('not-found')
    return new Blob(['x'])
  }

  await runSync(tools)

  expect(log).toContain('file 1/11')
  expect(log.at(-1)).toBe('DONE [{"courseName":"Calculus","part":"10.pdf","reason":"Canvas could not find it"}]')
})

test('skips a class that fails, using the name it was chosen by', async () => {
  const { log, tools } = setUp({ '1': new CanvasError('refused'), '2': reading('Physics', []) })

  await runSync(tools)

  expect(log.at(-1)).toBe('DONE [{"courseName":"Class 1","part":"The whole class","reason":"Canvas refused access"}]')
})

test('counts as failed when no class could be read', async () => {
  const { log, tools } = setUp({ '1': new CanvasError('unreachable') })

  await runSync(tools)

  expect(log.at(-1)).toMatch(/^FAILED/)
})

test('stops when Canvas logs you out', async () => {
  const { log, saved, tools } = setUp({ '1': reading('Calculus', []), '2': new CanvasError('logged-out'), '3': reading('Art', []) })

  await runSync(tools)

  expect(log).not.toContain('read 3')
  expect(log.at(-1)).toMatch(/^LOGGED_OUT/)
  expect(saved.state).toBeNull()
})

test('stops quietly when the site has ended the sync', async () => {
  const { log, saved, tools } = setUp({ '1': reading('Calculus', []), '2': reading('Physics', []) })
  tools.uploadCourse = async () => {
    throw new SyncEndedError()
  }

  await runSync(tools)

  expect(log).toEqual(['read 1'])
  expect(saved.state).toBeNull()
})

test('leaves a newer sync alone', async () => {
  const { log, saved, tools } = setUp({ '1': reading('Calculus', []), '2': reading('Physics', []) })
  const newer = newSync('newer', 'https://canvas.example.edu', [{ canvasId: '9', name: 'Art' }])
  tools.uploadCourse = async () => {
    saved.state = newer
    return []
  }

  await runSync(tools)

  expect(saved.state).toEqual(newer)
  expect(log).toEqual(['read 1'])
})

test('reports how far along it is', async () => {
  const progress: unknown[] = []
  const { tools } = setUp(
    { '1': reading('Calculus', ['10']) },
    { reportProgress: async (report) => void progress.push(report) },
  )

  await runSync(tools)

  expect(progress).toEqual([
    { currentStep: 'Reading Class 1', filesTotal: 0, filesDone: 0 },
    { currentStep: 'Downloading files', filesTotal: 1, filesDone: 0 },
    { currentStep: 'Downloading files', filesTotal: 1, filesDone: 1 },
  ])
})
