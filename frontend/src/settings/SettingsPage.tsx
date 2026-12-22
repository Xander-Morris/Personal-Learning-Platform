import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { chooseClass, fetchCanvas } from '../api/canvas.ts'
import { removeCourse, fetchCourses } from '../api/courses.ts'
import { useAutoRefresh } from '../canvas/useAutoRefresh.ts'
import { listCanvasCourses, useExtension } from '../canvas/useExtension.ts'

interface Row {
  canvasId: string
  name: string
  termName: string | null
  included: boolean
  /** Our own ID, once the class has been read. */
  courseId: string | null
}

export default function SettingsPage() {
  return (
    <>
      <h1 className="text-4xl font-semibold tracking-tight">Settings</h1>
      <Classes />
    </>
  )
}

function Classes() {
  const queryClient = useQueryClient()
  const extension = useExtension()
  const canvas = useQuery({ queryKey: ['canvas'], queryFn: fetchCanvas })
  const imported = useQuery({ queryKey: ['courses'], queryFn: fetchCourses })
  const listed = useQuery({
    queryKey: ['canvas-courses', extension.canvasOrigin],
    queryFn: listCanvasCourses,
    enabled: extension.status === 'ready' && !!extension.canvasOrigin,
    retry: false,
    refetchOnWindowFocus: false,
  })
  const { refresh } = useAutoRefresh(extension, canvas.data)

  const origin = extension.canvasOrigin ?? canvas.data?.origin
  const choose = useMutation({
    mutationFn: ({ canvasId, included }: Row) => chooseClass(origin!, canvasId, included),
    onSuccess: (_, { included }) => included && extension.status === 'ready' && refresh(),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['canvas'] }),
  })

  const error = canvas.error ?? imported.error
  if (error) return <p role="alert">{error.message}</p>
  if (!canvas.data || !imported.data || extension.status === 'checking') return null

  const choices = new Map(canvas.data.choices.filter((choice) => choice.canvasOrigin === origin).map((choice) => [choice.canvasId, choice.included]))
  const ids = new Map(imported.data.map((course) => [course.canvasId, course.id]))
  // Without the extension, only the classes that were read before are known.
  const known = listed.data ?? (listed.isFetching ? [] : imported.data).map((course) => ({ ...course, current: true }))
  const rows = known.map(({ canvasId, name, termName, current }): Row => ({
    canvasId, name, termName, included: choices.get(canvasId) ?? current, courseId: ids.get(canvasId) ?? null,
  }))

  return (
    <section className="mt-10 max-w-2xl">
      <h2 className="text-2xl font-semibold tracking-tight">Classes</h2>
      <p className="mt-3 text-ink-soft">
        Classes that are running now are switched on by themselves. A class that is switched off isn’t read, and gives
        no suggestions.
      </p>
      {listed.isFetching && !listed.data && <p role="status" className="mt-4">Reading your class list from Canvas…</p>}
      {(listed.error ?? choose.error) && (
        <p role="alert" className="mt-4 text-danger">
          {(listed.error ?? choose.error)!.message}
        </p>
      )}
      {rows.length === 0 && !listed.isFetching && <p className="mt-4">No classes yet. Connect Canvas to add them.</p>}
      <ul className="mt-4 divide-y divide-line/40 border-y border-line/40">
        {rows.map((row) => (
          <li key={row.canvasId} className="flex flex-wrap items-baseline gap-x-5 gap-y-1 py-2.5">
            <label className="flex grow cursor-pointer items-baseline gap-3">
              <input
                type="checkbox"
                className="size-4 shrink-0 translate-y-0.5 accent-ink"
                checked={row.included}
                disabled={choose.isPending}
                onChange={(event) => choose.mutate({ ...row, included: event.target.checked })}
              />
              <span>{row.name}</span>
            </label>
            {row.termName && <span className="text-sm text-ink-soft">{row.termName}</span>}
            {row.courseId && <Remove courseId={row.courseId} name={row.name} />}
          </li>
        ))}
      </ul>
    </section>
  )
}

function Remove({ courseId, name }: { courseId: string; name: string }) {
  const queryClient = useQueryClient()
  const [isAsking, setIsAsking] = useState(false)
  const remove = useMutation({
    mutationFn: () => removeCourse(courseId),
    onSuccess: () => queryClient.invalidateQueries(),
  })

  if (!isAsking) {
    return (
      <button type="button" className="link text-sm" aria-label={`Remove ${name}`} onClick={() => setIsAsking(true)}>
        Remove
      </button>
    )
  }
  return (
    <div className="w-full pl-7 text-sm">
      <p>This deletes its files and topics from this site and switches it off. Canvas doesn’t change.</p>
      {remove.error && <p role="alert" className="text-danger">{remove.error.message}</p>}
      <div className="mt-1 flex gap-5">
        <button type="button" className="link text-danger" disabled={remove.isPending} onClick={() => remove.mutate()}>
          Yes, remove it
        </button>
        <button type="button" className="link" onClick={() => setIsAsking(false)}>
          Cancel
        </button>
      </div>
    </div>
  )
}
