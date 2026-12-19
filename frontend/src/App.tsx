import { useQuery } from '@tanstack/react-query'
import { fetchStatus, type ServiceState } from './api/status.ts'

type DisplayState = ServiceState | 'CHECKING' | 'UNKNOWN'

const display: Record<DisplayState, { label: string; dot: string }> = {
  UP: { label: 'connected', dot: 'bg-green-600' },
  DOWN: { label: 'not connected', dot: 'bg-red-600' },
  CHECKING: { label: 'checking…', dot: 'bg-slate-400' },
  UNKNOWN: { label: 'unknown', dot: 'bg-slate-400' },
}

function StatusRow({ name, state }: { name: string; state: DisplayState }) {
  const { label, dot } = display[state]
  return (
    <li className="flex items-center gap-3 py-2">
      <span aria-hidden="true" className={`size-3 rounded-full ${dot}`} />
      <span>{`${name}: ${label}`}</span>
    </li>
  )
}

export default function App() {
  const { data, isError } = useQuery({
    queryKey: ['status'],
    queryFn: fetchStatus,
    // Polling already retries, so show a failure straight away.
    retry: false,
    refetchInterval: 5000,
  })

  // After a failed refresh, `data` still holds the last good answer, so check the error first.
  const backend = isError ? 'DOWN' : (data?.backend ?? 'CHECKING')
  const database = isError ? 'UNKNOWN' : (data?.database ?? 'CHECKING')

  return (
    <main className="mx-auto max-w-xl px-6 py-16 text-slate-900">
      <h1 className="text-2xl font-semibold">Personal Learning Platform</h1>
      <ul className="mt-6">
        <StatusRow name="Backend" state={backend} />
        <StatusRow name="Database" state={database} />
      </ul>
      {isError && (
        <p role="alert" className="mt-4 text-red-700">
          Could not reach the backend. Is it running on port 8080?
        </p>
      )}
    </main>
  )
}
