import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { fetchCanvas } from '../api/canvas.ts'
import { fetchCourses } from '../api/courses.ts'
import type { User } from '../api/users.ts'
import ClassChooser from '../canvas/ClassChooser.tsx'
import SetupGuide from '../canvas/SetupGuide.tsx'
import SyncBar from '../canvas/SyncBar.tsx'
import SyncStatus from '../canvas/SyncStatus.tsx'
import { useExtension } from '../canvas/useExtension.ts'
import CourseList from '../courses/CourseList.tsx'
import DueSoon from '../courses/DueSoon.tsx'

export default function HomePage({ user }: { user: User }) {
  const queryClient = useQueryClient()
  const extension = useExtension()
  const [isChoosing, setIsChoosing] = useState(false)
  const canvas = useQuery({
    queryKey: ['canvas'],
    queryFn: fetchCanvas,
    refetchInterval: (query) => (query.state.data?.latestSync?.status === 'RUNNING' ? 2000 : false),
    refetchIntervalInBackground: true,
  })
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
  // Class IDs mean nothing on another Canvas site.
  const lastChoice = sync && canvas.data.origin === extension.canvasOrigin ? sync.courseIds : null

  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3">
        <h1 className="text-4xl font-semibold tracking-tight">{hasCourses ? 'Your classes' : `Welcome, ${user.firstName}`}</h1>
        {hasCourses && !isChoosing && (
          <SyncBar
            extension={extension}
            courses={courses.data}
            lastChoice={lastChoice}
            isRunning={isRunning}
            onChoose={() => setIsChoosing(true)}
          />
        )}
      </div>

      {sync && (
        <SyncStatus
          sync={sync}
          onRestart={extension.canvasOrigin && !isChoosing ? () => setIsChoosing(true) : undefined}
        />
      )}
      {isChoosing && extension.canvasOrigin && (
        <section className="mt-8 max-w-2xl">
          <h2 className="mb-4 text-2xl font-semibold tracking-tight">Choose classes to sync</h2>
          <ClassChooser
            canvasOrigin={extension.canvasOrigin}
            lastChoice={lastChoice}
            onDone={() => setIsChoosing(false)}
            onCancel={() => setIsChoosing(false)}
          />
        </section>
      )}
      {/* Also during a sync if the extension is gone, because the sync can't finish without it. */}
      {!hasCourses && !isChoosing && (!isRunning || !extension.canvasOrigin) && (
        <SetupGuide extension={extension} lastChoice={lastChoice} />
      )}
      {hasCourses && (
        <div className="mt-10 grid gap-12 md:grid-cols-[1fr_20rem]">
          <CourseList courses={courses.data} />
          <DueSoon />
        </div>
      )}
    </>
  )
}
