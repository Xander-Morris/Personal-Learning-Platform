import { useMutation, useQueryClient } from '@tanstack/react-query'
import { setReadingPaused, type Reading } from '../api/reading.ts'
import { plural } from '../format.ts'
import { useReading } from './useReading.ts'

/** Says how far reading is, for as long as there is something left. */
export default function ReadingStatus() {
  const queryClient = useQueryClient()
  const { data: reading } = useReading()
  const setPaused = useMutation({
    mutationFn: setReadingPaused,
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['reading'] }),
  })
  if (!reading || (reading.left === 0 && !reading.paused)) return null

  const { text, button, paused } = action(reading)
  return (
    <div className="mt-4 max-w-2xl">
      <p>
        <span role="status">{text}</span>{' '}
        <button type="button" className="link" disabled={setPaused.isPending} onClick={() => setPaused.mutate(paused)}>
          {button}
        </button>
      </p>
      {setPaused.error && <p role="alert" className="text-danger">{setPaused.error.message}</p>}
    </div>
  )
}

function action({ left, paused, offline }: Reading) {
  const items = `${plural(left, 'item')} left`
  if (paused) return { text: `Reading your class material is paused, with ${items}.`, button: 'Continue', paused: false }
  if (offline) {
    return {
      text: 'Topics aren’t being read, because Ollama isn’t running or can’t load the model. Start it on the computer that runs this site, and close programs that use a lot of graphics memory.',
      button: 'Try again',
      paused: false,
    }
  }
  return { text: `Reading your class material, ${items}. Suggestions get better along the way.`, button: 'Pause', paused: true }
}
