import type { CourseSummary } from '../api/courses.ts'
import { timeAgo } from '../format.ts'
import DownloadExtension from './DownloadExtension.tsx'
import type { Extension } from './useExtension.ts'
import { useStartSync } from './useStartSync.ts'

interface Props {
  extension: Extension
  courses: CourseSummary[]
  lastChoice: string[] | null
  isRunning: boolean
  onChoose: () => void
}

/** When classes were last updated, and the way to update them. */
export default function SyncBar({ extension, courses, lastChoice, isRunning, onChoose }: Props) {
  const start = useStartSync(extension.canvasOrigin)
  const { status, canvasOrigin } = extension
  const newest = courses.map((course) => course.syncedAt).reduce((a, b) => (a > b ? a : b))

  if (status === 'missing' || status === 'outdated') {
    return (
      <details className="max-w-md">
        <summary className="cursor-pointer">
          {status === 'missing' ? 'Reinstall the extension to sync again.' : 'Update the extension to sync again.'}
        </summary>
        <div className="mt-4">
          <DownloadExtension />
        </div>
      </details>
    )
  }

  function syncAgain() {
    const names = new Map(courses.map((course) => [course.canvasId, course.name]))
    start.mutate(lastChoice!.map((canvasId) => ({ canvasId, name: names.get(canvasId) ?? `Class ${canvasId}` })))
  }

  return (
    <div className="flex flex-wrap items-center gap-x-5 gap-y-2">
      <span className="text-ink-soft">Synced {timeAgo(newest)}</span>
      {status === 'ready' && !canvasOrigin && <span>To sync, click the extension on your Canvas page.</span>}
      {canvasOrigin && (
        <>
          <button type="button" className="link" onClick={onChoose}>
            Change classes
          </button>
          {!!lastChoice?.length && !isRunning && (
            <button type="button" className="button" disabled={start.isPending} onClick={syncAgain}>
              Sync now
            </button>
          )}
        </>
      )}
      {start.error && (
        <p role="alert" className="w-full text-danger">
          {start.error.message}
        </p>
      )}
    </div>
  )
}
