import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState, type ReactNode } from 'react'
import { Link } from 'react-router'
import { fetchCanvas } from '../api/canvas.ts'
import { dismiss, fetchToday, undoDismissal, type TopicItem, type WorkItem } from '../api/today.ts'
import ConnectCanvas from '../canvas/ConnectCanvas.tsx'
import { needsSetup } from '../canvas/needsSetup.ts'
import SyncStatus from '../canvas/SyncStatus.tsx'
import { useAutoRefresh } from '../canvas/useAutoRefresh.ts'
import { useExtension } from '../canvas/useExtension.ts'
import { courseLabel, formatDue, timeAgo } from '../format.ts'
import { pageList } from './pageList.ts'
import ReadingStatus from './ReadingStatus.tsx'
import TodayTips from './TodayTips.tsx'
import { useReading } from './useReading.ts'

export default function TodayPage() {
  const queryClient = useQueryClient()
  const extension = useExtension()
  const canvas = useQuery({
    queryKey: ['canvas'],
    queryFn: fetchCanvas,
    refetchInterval: (query) => (query.state.data?.latestSync?.status === 'RUNNING' ? 2000 : false),
    refetchIntervalInBackground: true,
  })
  const refresh = useAutoRefresh(extension, canvas.data)
  const today = useQuery({ queryKey: ['today'], queryFn: fetchToday })
  const reading = useReading()

  // New material can change every part, and a finished sync gives the model something to read.
  const sync = canvas.data?.latestSync ?? null
  const arrived = `${sync?.id} ${sync?.status} ${sync?.coursesDone}`
  const left = reading.data?.left
  useEffect(() => {
    void queryClient.invalidateQueries({ queryKey: ['reading'] })
  }, [queryClient, arrived])
  useEffect(() => {
    void queryClient.invalidateQueries({ queryKey: ['today'] })
  }, [queryClient, arrived, left])

  const error = canvas.error ?? today.error
  if (error && !(canvas.data && today.data)) return <p role="alert">{error.message}</p>
  if (!canvas.data || !today.data) return null

  const { updatedAt, hasCurrentClasses, doNext, learn, review } = today.data
  const isSetUp = extension.status === 'checking' || !needsSetup(extension, canvas.data)

  return (
    <>
      <div className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-2">
        <h1 className="text-4xl font-semibold tracking-tight">Today</h1>
        <p className="flex items-baseline gap-4">
          {updatedAt && <span className="text-ink-soft">Updated {timeAgo(updatedAt)}</span>}
          {refresh.canRefresh && (
            <button type="button" className="link" disabled={refresh.isRefreshing} onClick={refresh.refresh}>
              Refresh
            </button>
          )}
        </p>
      </div>

      {refresh.problem && <p role="status" className="mt-6">{refresh.problem}</p>}
      {sync && <SyncStatus sync={sync} onRestart={refresh.canRefresh ? refresh.refresh : undefined} />}
      {hasCurrentClasses && <ReadingStatus />}
      {!isSetUp && !canvas.data.cardHidden && <ConnectCanvas extension={extension} canHide />}

      {hasCurrentClasses ? (
        <div className="mt-10 grid gap-x-14 gap-y-12 md:grid-cols-[3fr_2fr]">
          <Part title="Do next" hideLabel="I’ve done this" empty="Nothing due in the next 7 days." items={doNext} read={readWork} />
          <div className="grid content-start gap-12">
            <Part title="Learn this week" hideLabel="I know this" empty="Nothing new this week." items={learn} read={readTopic} />
            <Part title="Review" hideLabel="I know this" empty="Nothing needs review right now." items={review} read={readTopic} />
            <TodayTips />
          </div>
        </div>
      ) : (
        <Nothing isConnected={!!(canvas.data.origin || extension.canvasOrigin)} isCardShown={!isSetUp && !canvas.data.cardHidden}
          isWaiting={sync?.status === 'RUNNING' || (extension.status === 'checking' && !canvas.data.origin)} />
      )}
    </>
  )
}

function Nothing({ isConnected, isCardShown, isWaiting }: { isConnected: boolean; isCardShown: boolean; isWaiting: boolean }) {
  if (isWaiting || (isCardShown && !isConnected)) return null
  const settings = <Link to="/settings" className="link">Settings</Link>
  return isConnected ? (
    <p className="mt-10 max-w-2xl">
      None of your classes are running right now. New ones appear by themselves. To use a class that has ended, switch it
      on in {settings}.
    </p>
  ) : (
    <p className="mt-10 max-w-2xl">Canvas isn’t connected, so there is nothing to suggest yet. You can connect it in {settings}.</p>
  )
}

interface Entry {
  id: string
  name: string
  target: Parameters<typeof dismiss>[0]
  content: ReactNode
}

function Part<T>({ title, hideLabel, empty, items, read }: {
  title: string
  hideLabel: string
  empty: string
  items: T[]
  read: (item: T) => Entry
}) {
  const queryClient = useQueryClient()
  const [hidden, setHidden] = useState<{ id: string; name: string }[]>([])
  const reload = () => queryClient.invalidateQueries({ queryKey: ['today'] })
  const hide = useMutation({
    mutationFn: ({ target }: Entry) => dismiss(target),
    onSuccess: ({ id }, { name }) => {
      setHidden((others) => [...others, { id, name }])
      return reload()
    },
  })
  const undo = useMutation({
    mutationFn: undoDismissal,
    onSuccess: (_, id) => {
      setHidden((others) => others.filter((item) => item.id !== id))
      return reload()
    },
  })
  const error = hide.error ?? undo.error

  return (
    <section>
      <h2 className="text-2xl font-semibold tracking-tight">{title}</h2>
      {items.length === 0 && <p className="mt-3 text-ink-soft">{empty}</p>}
      {items.length > 0 && (
        <ul className="mt-3 divide-y divide-line/40 border-y border-line/40">
          {items.map(read).map((entry) => (
            <li key={entry.id} className="py-4 wrap-anywhere">
              {entry.content}
              <button
                type="button"
                className="link mt-2 text-sm"
                aria-label={`${hideLabel}: ${entry.name}`}
                disabled={hide.isPending}
                onClick={() => hide.mutate(entry)}
              >
                {hideLabel}
              </button>
            </li>
          ))}
        </ul>
      )}
      {error && <p role="alert" className="mt-3 text-danger">{error.message}</p>}
      <div role="status">
        {hidden.map(({ id, name }) => (
          <p key={id} className="mt-3 text-sm text-ink-soft">
            {name} is hidden.{' '}
            <button type="button" className="link" aria-label={`Undo hiding ${name}`} disabled={undo.isPending} onClick={() => undo.mutate(id)}>
              Undo
            </button>
          </p>
        ))}
      </div>
    </section>
  )
}

function readWork(work: WorkItem): Entry {
  const pages = work.startWith && pageList(work.startWith.title, work.startWith.pages)
  const isUrgent = !work.missing && new Date(work.dueAt).toDateString() === new Date().toDateString()
  return {
    id: work.assignmentId,
    name: work.name,
    target: { assignmentId: work.assignmentId },
    content: (
      <>
        <h3 className="text-lg font-semibold">
          <a href={work.url} target="_blank" rel="noreferrer" className="link font-semibold">{work.name}</a>
        </h3>
        <p className="text-ink-soft">
          {courseLabel(work.courseCode)},{' '}
          {work.missing ? (
            <span className="font-medium text-danger">Missing, was due {formatDue(work.dueAt)}</span>
          ) : (
            <span className={isUrgent ? 'rounded bg-marker px-1 font-medium text-ink' : undefined}>due {formatDue(work.dueAt)}</span>
          )}
        </p>
        {work.topics.length > 0 && (
          <p className="mt-2">
            Uses{' '}
            {work.topics.map(({ id, name }, index) => (
              <span key={id}>
                {index > 0 && ', '}
                <Link to={`/topics/${id}`} className="link">{name}</Link>
              </span>
            ))}
          </p>
        )}
        {work.startWith && (
          <p className="mt-1">
            Start with{' '}
            <a href={work.startWith.url} target="_blank" rel="noreferrer" className="link">{work.startWith.title}</a>
            {pages && `, ${pages}`}
          </p>
        )}
      </>
    ),
  }
}

function readTopic(topic: TopicItem): Entry {
  return {
    id: topic.topicId,
    name: topic.name,
    target: { topicId: topic.topicId },
    content: (
      <>
        <h3 className="text-lg font-semibold">
          <Link to={`/topics/${topic.topicId}`} className="link font-semibold">{topic.name}</Link>
        </h3>
        <p className="text-ink-soft">{courseLabel(topic.courseCode)}</p>
        <p className="mt-1">{topic.reason}</p>
      </>
    ),
  }
}
