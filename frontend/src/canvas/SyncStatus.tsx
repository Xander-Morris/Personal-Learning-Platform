import type { CanvasSync, SyncStatus as Status } from '../api/canvas.ts'
import { plural } from '../format.ts'

const ENDINGS: Partial<Record<Status, string>> = {
  LOGGED_OUT: 'You’re logged out of Canvas. Log in there, then press Refresh.',
  EXPIRED: 'Reading Canvas took too long and stopped. Press Refresh to get the rest.',
  REPLACED: 'A newer refresh took over.',
  FAILED: 'Reading Canvas stopped because of a problem. What arrived was kept.',
}

/** The progress of a running sync, or what is worth knowing about the last one. */
export default function SyncStatus({ sync, onRestart }: { sync: CanvasSync; onRestart?: () => void }) {
  if (sync.status === 'RUNNING') return <Progress sync={sync} onRestart={onRestart} />

  const ending = ENDINGS[sync.status]
  if (!ending && sync.skipped.length === 0) return null
  return (
    <div className="mt-6 max-w-2xl">
      {ending && <p role="status">{ending}</p>}
      {sync.skipped.length > 0 && <Skipped sync={sync} />}
    </div>
  )
}

function Progress({ sync, onRestart }: { sync: CanvasSync; onRestart?: () => void }) {
  const { coursesTotal, coursesDone, filesTotal, filesDone } = sync
  const files = filesTotal > 0 ? `, ${filesDone} of ${plural(filesTotal, 'file')}` : ''
  return (
    <section className="mt-6 max-w-2xl rounded bg-white p-5" aria-label="Sync progress">
      <p role="status" className="font-medium">
        {sync.currentStep ?? 'Starting'}
      </p>
      <progress
        className="sync-progress mt-3"
        aria-label="Sync progress"
        value={coursesDone + filesDone}
        max={coursesTotal + filesTotal}
      />
      <p className="mt-2 text-sm text-ink-soft">{`${coursesDone} of ${plural(coursesTotal, 'class', 'classes')}${files}`}</p>
      <p className="mt-2 text-sm text-ink-soft">
        Keep the browser open. You can use other tabs, or look at classes that have arrived.
      </p>
      {onRestart && (
        <p className="mt-2 text-sm text-ink-soft">
          Nothing happening?{' '}
          <button type="button" className="link" onClick={onRestart}>
            Start again
          </button>
        </p>
      )}
    </section>
  )
}

function Skipped({ sync: { status, skipped } }: { sync: CanvasSync }) {
  const byCourse = Map.groupBy(skipped, (item) => item.courseName)
  return (
    <details className="mt-3">
      <summary className="cursor-pointer font-medium">
        {skipped.length === 1 ? '1 thing was skipped' : `${skipped.length} things were skipped`}
      </summary>
      <p className="mt-3 text-ink-soft">
        These may still open in Canvas itself.{status === 'DONE' && ' Everything else was imported.'}
      </p>
      {[...byCourse].map(([course, items]) => (
        <div key={course} className="mt-4">
          <h3 className="font-semibold">{course}</h3>
          <ul className="mt-1 list-disc space-y-1 pl-5">
            {items.map((item, index) => (
              <li key={index}>{`${item.part}: ${item.reason}`}</li>
            ))}
          </ul>
        </div>
      ))}
    </details>
  )
}
