import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { fetchTopic, writeExplanation, type Topic } from '../api/topics.ts'
import { courseLabel, formatDue } from '../format.ts'
import { pageList } from '../today/pageList.ts'
import { TipForm, TipList } from './Tips.tsx'

export default function TopicPage() {
  const { topicId = '' } = useParams()
  const { data: topic, error } = useQuery({ queryKey: ['topic', topicId], queryFn: () => fetchTopic(topicId) })

  if (error && !topic) return <p role="alert">{error.message}</p>
  if (topic === undefined) return null
  if (topic === null) {
    return (
      <p>
        This topic no longer exists. Its material may have been replaced in Canvas. <Link to="/" className="link">Go to Today</Link>
      </p>
    )
  }

  return (
    <>
      <Link to="/" className="link">Today</Link>
      <h1 className="mt-4 text-4xl font-semibold tracking-tight text-balance wrap-anywhere">{topic.name}</h1>
      <p className="mt-2 text-ink-soft">{courseLabel(topic.courseCode)}</p>
      <div className="mt-8 grid gap-x-14 gap-y-12 md:grid-cols-[3fr_2fr]">
        <Explanation topic={topic} />
        <div className="grid content-start gap-12">
          <section>
            <h2 className="text-2xl font-semibold tracking-tight">Where it’s taught</h2>
            <ul className="mt-3 grid gap-2 wrap-anywhere">
              {topic.sources.map((source) => {
                const pages = pageList(source.title, source.pages)
                return (
                  <li key={source.url}>
                    <a href={source.url} target="_blank" rel="noreferrer" className="link">{source.title}</a>
                    {pages && `, ${pages}`}
                  </li>
                )
              })}
            </ul>
          </section>
          <section>
            <h2 className="text-2xl font-semibold tracking-tight">Coming up</h2>
            {topic.work.length === 0 && <p className="mt-3 text-ink-soft">No upcoming work uses this.</p>}
            <ul className="mt-3 grid gap-3 wrap-anywhere">
              {topic.work.map((work) => (
                <li key={work.id}>
                  <a href={work.url} target="_blank" rel="noreferrer" className="link">{work.name}</a>
                  <span className="block text-sm text-ink-soft">due {formatDue(work.dueAt)}</span>
                </li>
              ))}
            </ul>
          </section>
          <section>
            <h2 className="text-2xl font-semibold tracking-tight">Your tips</h2>
            <div className="mt-3">
              <TipForm label="What do you find hard about this? (optional)" topicId={topic.id} />
            </div>
            <TipList tips={topic.tips} />
          </section>
        </div>
      </div>
    </>
  )
}

/** Written when the topic is opened for the first time, or after its material or tips changed. */
function Explanation({ topic }: { topic: Topic }) {
  const isNeeded = topic.explanation === null || topic.explanationOutdated
  // The tips are part of the key, so another change asks again.
  const changes = topic.tips.map((tip) => [tip.id, tip.text, tip.sorted])
  const written = useQuery({
    queryKey: ['explanation', topic.id, topic.sources, changes],
    queryFn: () => writeExplanation(topic.id),
    enabled: isNeeded,
    retry: false,
    refetchOnWindowFocus: false,
    staleTime: Infinity,
  })
  const text = (isNeeded && written.data?.explanation) || topic.explanation

  return (
    <section className="max-w-prose">
      <p className="text-lg">{topic.summary}</p>
      {text && <p className="mt-5 whitespace-pre-line wrap-anywhere">{text}</p>}
      {written.isFetching && (
        <p role="status" className="mt-5 text-ink-soft">{text ? 'Updating the explanation…' : 'Writing an explanation…'}</p>
      )}
      {written.error && !written.isFetching && (
        <div className="mt-5">
          <p role="alert">{written.error.message}</p>
          <button type="button" className="link mt-1" onClick={() => written.refetch()}>
            Try again
          </button>
        </div>
      )}
      {text && (
        <p className="mt-5 text-sm text-ink-soft">
          Written by a model on this computer from your class material. It can be wrong, so check it with the sources.
        </p>
      )}
    </section>
  )
}
