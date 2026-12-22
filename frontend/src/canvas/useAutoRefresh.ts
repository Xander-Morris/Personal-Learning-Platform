import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useEffectEvent } from 'react'
import { abandonSync, createSync, fetchCanvas, type Canvas } from '../api/canvas.ts'
import { askExtension } from './extension.ts'
import { listCanvasCourses, type Extension } from './useExtension.ts'

const HOUR = 60 * 60 * 1000

/** A running sync counts as recent however long ago it started, because the backend ends it after an hour. */
function isDue({ latestSync }: Canvas) {
  return !latestSync || (latestSync.status !== 'RUNNING' && Date.now() - new Date(latestSync.startedAt).getTime() > HOUR)
}

/** Reads Canvas when the last time was over an hour ago. */
export function useAutoRefresh({ status, canvasOrigin }: Extension, canvas: Canvas | undefined) {
  const queryClient = useQueryClient()
  const start = useMutation({
    mutationFn: ({ isAsked }: { isAsked: boolean }) =>
      // Only one tab may start. The others leave it to that one.
      navigator.locks.request('auto-refresh', { ifAvailable: true }, async (lock) => {
        if (!lock) return
        const latest = await fetchCanvas()
        if (isAsked || isDue(latest)) await readClasses(canvasOrigin!, latest.choices)
      }),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['canvas'] }),
  })

  const canStart = status === 'ready' && !!canvasOrigin && !!canvas
  const startIfDue = useEffectEvent(() => {
    if (canStart && !start.isPending && isDue(canvas)) start.mutate({ isAsked: false })
  })
  useEffect(() => {
    if (canStart) startIfDue()
  }, [canStart])
  useEffect(() => {
    // Also on coming back, for example after logging in to Canvas in another tab.
    const onReturn = () => document.visibilityState === 'visible' && startIfDue()
    document.addEventListener('visibilitychange', onReturn)
    return () => document.removeEventListener('visibilitychange', onReturn)
  }, [])

  return {
    refresh: () => start.mutate({ isAsked: true }),
    canRefresh: canStart,
    isRefreshing: start.isPending || canvas?.latestSync?.status === 'RUNNING',
    problem: start.error?.message ?? null,
  }
}

async function readClasses(canvasOrigin: string, choices: Canvas['choices']) {
  const mine = new Map(choices.filter((choice) => choice.canvasOrigin === canvasOrigin).map((choice) => [choice.canvasId, choice.included]))
  const courses = (await listCanvasCourses())
    .filter((course) => mine.get(course.canvasId) ?? course.current)
    .map(({ canvasId, name }) => ({ canvasId, name }))
  if (courses.length === 0) return

  const { token } = await createSync(canvasOrigin, courses.map((course) => course.canvasId))
  try {
    await askExtension({ type: 'start-sync', token, courses }, 10_000)
  } catch (error) {
    await abandonSync(token)
    throw error
  }
}
