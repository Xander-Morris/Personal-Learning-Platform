import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { plural } from '../format.ts'
import { listCanvasCourses } from './useExtension.ts'
import { useStartSync } from './useStartSync.ts'

interface Props {
  canvasOrigin: string
  /** The classes of the last sync, or null before the first one. */
  lastChoice: string[] | null
  onDone?: () => void
  onCancel?: () => void
}

export default function ClassChooser({ canvasOrigin, lastChoice, onDone, onCancel }: Props) {
  const { data: courses, error, isFetching, refetch } = useQuery({
    queryKey: ['canvas-courses', canvasOrigin],
    queryFn: listCanvasCourses,
    retry: false,
    refetchOnWindowFocus: false,
  })
  // Only what was changed by hand. Everything else keeps its starting value.
  const [changes, setChanges] = useState<Record<string, boolean>>({})
  const start = useStartSync(canvasOrigin, onDone)

  if (isFetching && !courses) return <p role="status">Reading your class list from Canvas…</p>
  if (!courses) {
    return (
      <>
        <p role="alert">{error?.message}</p>
        <button type="button" className="button mt-4" onClick={() => refetch()}>
          Try again
        </button>
      </>
    )
  }
  if (courses.length === 0) return <p>Canvas doesn’t list any classes for you.</p>

  const isChosen = (course: (typeof courses)[number]) =>
    changes[course.canvasId] ?? (lastChoice ? lastChoice.includes(course.canvasId) : course.suggested)
  const chosen = courses.filter(isChosen)

  return (
    <form
      onSubmit={(event) => {
        event.preventDefault()
        start.mutate(chosen.map(({ canvasId, name }) => ({ canvasId, name })))
      }}
    >
      <fieldset>
        <legend className="sr-only">Classes to sync</legend>
        <ul className="divide-y divide-line/40 border-y border-line/40">
          {courses.map((course) => (
            <li key={course.canvasId}>
              <label className="flex cursor-pointer items-baseline gap-3 py-2.5">
                <input
                  type="checkbox"
                  className="size-4 shrink-0 translate-y-0.5 accent-ink"
                  checked={isChosen(course)}
                  onChange={(event) => setChanges({ ...changes, [course.canvasId]: event.target.checked })}
                />
                <span className="grow">{course.name}</span>
                {course.termName && <span className="text-right text-sm text-ink-soft">{course.termName}</span>}
              </label>
            </li>
          ))}
        </ul>
      </fieldset>
      {start.error && (
        <p role="alert" className="mt-4 text-danger">
          {start.error.message}
        </p>
      )}
      <div className="mt-5 flex items-center gap-5">
        <button className="button" disabled={chosen.length === 0 || start.isPending}>
          Sync {plural(chosen.length, 'class', 'classes')}
        </button>
        {onCancel && (
          <button type="button" className="link" onClick={onCancel}>
            Cancel
          </button>
        )}
      </div>
    </form>
  )
}
