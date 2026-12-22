import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { Link } from 'react-router'
import { addTip, changeTip, deleteTip, type Tip } from '../api/topics.ts'

const MAX_LENGTH = 500

/** A tip can change reviews, explanations and other pages that show it. */
function useReload() {
  const queryClient = useQueryClient()
  return () =>
    Promise.all(['tips', 'today', 'topic'].map((key) => queryClient.invalidateQueries({ queryKey: [key] })))
}

export function TipForm({ label, topicId }: { label: string; topicId?: string }) {
  const id = useId()
  const reload = useReload()
  const [text, setText] = useState('')
  const add = useMutation({
    mutationFn: addTip,
    onSuccess: () => {
      setText('')
      return reload()
    },
  })

  return (
    <form
      onSubmit={(event) => {
        event.preventDefault()
        if (text.trim()) add.mutate({ text: text.trim(), topicId })
      }}
    >
      <label htmlFor={id}>{label}</label>
      <textarea id={id} className="field" rows={2} maxLength={MAX_LENGTH} value={text} onChange={(event) => setText(event.target.value)} />
      {add.error && <p role="alert" className="mt-2 text-danger">{add.error.message}</p>}
      <button type="submit" className="button mt-3" disabled={add.isPending}>
        Add
      </button>
    </form>
  )
}

/** The topics are left out on a topic's own page. */
export function TipList({ tips, showTopics = false }: { tips: Tip[]; showTopics?: boolean }) {
  if (tips.length === 0) return null
  return (
    <ul className="mt-6 divide-y divide-line/40 border-y border-line/40">
      {tips.map((tip) => <Item key={tip.id} tip={tip} showTopics={showTopics} />)}
    </ul>
  )
}

function Item({ tip, showTopics }: { tip: Tip; showTopics: boolean }) {
  const id = useId()
  const reload = useReload()
  const [draft, setDraft] = useState<string | null>(null)
  const change = useMutation({
    mutationFn: (to: Parameters<typeof changeTip>[1]) => changeTip(tip.id, to),
    onSuccess: () => {
      setDraft(null)
      return reload()
    },
  })
  const remove = useMutation({ mutationFn: () => deleteTip(tip.id), onSuccess: reload })
  const error = change.error ?? remove.error
  const isBusy = change.isPending || remove.isPending

  return (
    <li className="py-3 wrap-anywhere">
      {draft === null ? (
        <>
          <p className={tip.sorted ? 'text-ink-soft' : undefined}>{tip.text}</p>
          {showTopics && <Match tip={tip} />}
          {tip.sorted && <p className="text-sm text-ink-soft">Sorted</p>}
          <div className="mt-2 flex flex-wrap gap-x-5 gap-y-1 text-sm">
            <button type="button" className="link" disabled={isBusy} onClick={() => change.mutate({ sorted: !tip.sorted })}>
              {tip.sorted ? 'Still hard' : 'I’ve sorted this'}
            </button>
            <button type="button" className="link" onClick={() => setDraft(tip.text)}>
              Edit
            </button>
            <button type="button" className="link" disabled={isBusy} onClick={() => remove.mutate()}>
              Delete
            </button>
          </div>
        </>
      ) : (
        <form
          onSubmit={(event) => {
            event.preventDefault()
            if (draft.trim()) change.mutate({ text: draft.trim() })
          }}
        >
          <label htmlFor={id}>Your tip</label>
          <textarea id={id} className="field" rows={2} maxLength={MAX_LENGTH} value={draft} onChange={(event) => setDraft(event.target.value)} />
          <div className="mt-2 flex gap-5 text-sm">
            <button type="submit" className="link" disabled={isBusy}>
              Save
            </button>
            <button type="button" className="link" onClick={() => setDraft(null)}>
              Cancel
            </button>
          </div>
        </form>
      )}
      {error && <p role="alert" className="mt-2 text-danger">{error.message}</p>}
    </li>
  )
}

function Match({ tip: { topics, matched } }: { tip: Tip }) {
  if (topics.length === 0) {
    return (
      <p className="text-sm text-ink-soft">
        {matched ? 'Not matched to a topic yet.' : 'Its topics haven’t been looked up yet.'}
      </p>
    )
  }
  return (
    <p className="text-sm text-ink-soft">
      About{' '}
      {topics.map(({ id, name }, index) => (
        <span key={id}>
          {index > 0 && ', '}
          <Link to={`/topics/${id}`} className="link">{name}</Link>
        </span>
      ))}
    </p>
  )
}
