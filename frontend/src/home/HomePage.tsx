import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { fetchCanvas } from '../api/canvas.ts'
import { fetchCourses } from '../api/courses.ts'
import type { User } from '../api/users.ts'
import SetupGuide from '../canvas/SetupGuide.tsx'
import SyncStatus from '../canvas/SyncStatus.tsx'
import { useAutoRefresh } from '../canvas/useAutoRefresh.ts'
import { useExtension } from '../canvas/useExtension.ts'
import CourseList from '../courses/CourseList.tsx'
import DueSoon from '../courses/DueSoon.tsx'

export default function HomePage({ user }: { user: User }) {
  const queryClient = useQueryClient()
  const extension = useExtension()
  const canvas = useQuery({
    queryKey: ['canvas'],
    queryFn: fetchCanvas,
    refetchInterval: (query) => (query.state.data?.latestSync?.status === 'RUNNING' ? 2000 : false),
    refetchIntervalInBackground: true,
  })
  const reading = useAutoRefresh(extension, canvas.data)
  const courses = useQuery({ queryKey: ['courses'], queryFn: fetchCourses })

  // Show each class as it arrives, and the final state once the sync ends.
  const sync = canvas.data?.latestSync ?? null
  const isRunning = sync?.status === 'RUNNING'
  const arrived = `${sync?.id} ${sync?.status} ${sync?.coursesDone}`
  useEffect(() => {
    void queryClient.invalidateQueries({ queryKey: ['courses'] })
    void queryClient.invalidateQueries({ queryKey: ['course'] })
  }, [queryClient, arrived])

  const error = canvas.error ?? courses.error
  if (error) return <p role="alert">{error.message}</p>
  if (!canvas.data || !courses.data) return null

  const hasCourses = courses.data.length > 0

  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3">
        <h1 className="text-4xl font-semibold tracking-tight">{hasCourses ? 'Your classes' : `Welcome, ${user.firstName}`}</h1>
        {reading.canRefresh && (
          <button type="button" className="link" disabled={reading.isRefreshing} onClick={reading.refresh}>
            Refresh
          </button>
        )}
      </div>

      {reading.problem && <p role="status" className="mt-6">{reading.problem}</p>}
      {sync && <SyncStatus sync={sync} onRestart={reading.canRefresh ? reading.refresh : undefined} />}
      {/* Also during a sync if the extension is gone, because the sync can't finish without it. */}
      {!hasCourses && (!isRunning || !extension.canvasOrigin) && <SetupGuide extension={extension} />}
      {hasCourses && (
        <div className="mt-10 grid gap-12 md:grid-cols-[1fr_20rem]">
          <CourseList courses={courses.data} />
          <DueSoon />
        </div>
      )}
    </>
  )
}
