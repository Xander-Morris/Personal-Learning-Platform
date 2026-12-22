import { useQuery } from '@tanstack/react-query'
import { fetchReading } from '../api/reading.ts'

export function useReading() {
  return useQuery({
    queryKey: ['reading'],
    queryFn: fetchReading,
    refetchInterval: ({ state: { data } }) => (data && data.left > 0 && !data.paused ? 5000 : false),
  })
}
