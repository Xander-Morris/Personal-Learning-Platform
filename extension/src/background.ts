import type { FromExtension, ToExtension } from '../../shared/extension-messages.ts'
import { CanvasClient, CanvasError } from './canvas/client.ts'
import { listCourses, readCourse } from './canvas/reader.ts'
import { connectedCanvas, finishConnecting } from './connection.ts'
import { SITE } from './site.ts'
import { newSync, runSync, type SyncState } from './sync/runner.ts'
import { Uploader } from './sync/uploader.ts'

const ALARM = 'continue-sync'

/** The token of the sync that is running in this copy of the background script. */
let running: string | null = null

// Session storage is kept in memory and cleared when the browser closes, so the token never reaches the disk.
const load = async () => (await chrome.storage.session.get<{ sync?: SyncState | null }>('sync')).sync ?? null
const save = (sync: SyncState | null) => chrome.storage.session.set({ sync })

async function continueSync() {
  const state = await load()
  if (!state) {
    await chrome.alarms.clear(ALARM)
    return
  }
  if (running === state.token) return

  running = state.token
  const client = new CanvasClient(state.canvasOrigin)
  const uploader = new Uploader(SITE, state.token)
  try {
    await runSync({
      load,
      save,
      readCourse: (id) => readCourse(client, id),
      download: (url) => client.download(url),
      uploadCourse: (id, course) => uploader.course(id, course),
      uploadFile: (courseId, fileId, contents) => uploader.file(courseId, fileId, contents),
      reportProgress: (progress) => uploader.progress(progress),
      finish: (outcome, skipped) => uploader.finish(outcome, skipped),
    })
  } catch (error) {
    // The site couldn't be told that the sync finished. It will show it as expired.
    console.error('The sync stopped', error)
  } finally {
    if (running === state.token) running = null
  }
}

async function answer(message: ToExtension): Promise<FromExtension> {
  const canvasOrigin = await connectedCanvas()
  if (message.type === 'hello') {
    return { type: 'hello', version: chrome.runtime.getManifest().version, canvasOrigin }
  }
  if (!canvasOrigin) return { type: 'error', reason: 'no-canvas' }

  if (message.type === 'list-courses') {
    try {
      return { type: 'courses', courses: await listCourses(new CanvasClient(canvasOrigin), new Date()) }
    } catch (error) {
      const isLoggedOut = error instanceof CanvasError && error.reason === 'logged-out'
      return { type: 'error', reason: isLoggedOut ? 'logged-out' : 'unreachable' }
    }
  }

  await save(newSync(message.token, canvasOrigin, message.courses))
  // The browser stops an idle extension after 30 seconds. The alarm wakes it to finish the work.
  await chrome.alarms.create(ALARM, { periodInMinutes: 0.5 })
  void continueSync()
  return { type: 'started' }
}

chrome.runtime.onMessage.addListener((message: ToExtension, _sender, respond) => {
  void answer(message).then(respond)
  return true // Keeps the channel open for the answer.
})
chrome.alarms.onAlarm.addListener(() => void continueSync())
chrome.runtime.onInstalled.addListener(async () => {
  // Browsers add the bridge only to pages opened later, so add it to those that are already open.
  for (const tab of await chrome.tabs.query({ url: `${SITE}/*` })) {
    await chrome.scripting.executeScript({ target: { tabId: tab.id! }, files: ['bridge.js'] }).catch(() => {})
  }
})
chrome.permissions.onAdded.addListener(() => void finishConnecting())
