import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { fetchTips } from '../api/topics.ts'
import { TipForm, TipList } from '../topics/Tips.tsx'

export default function TodayTips() {
  const queryClient = useQueryClient()
  const { data: tips, error } = useQuery({
    queryKey: ['tips'],
    queryFn: fetchTips,
    // The model usually needs a few seconds to find the topics of a new tip.
    refetchInterval: ({ state: { data } }) => (data?.some((tip) => !tip.matched && !tip.sorted) ? 5000 : false),
  })

  // A match gives its topics a reason to be reviewed.
  const matches = tips?.flatMap((tip) => tip.topics.map((topic) => tip.id + topic.id)).join()
  useEffect(() => {
    void queryClient.invalidateQueries({ queryKey: ['today'] })
  }, [queryClient, matches])

  return (
    <section>
      <TipForm label="Finding something hard? Describe it, and its topics move to Review. (optional)" />
      {error && <p role="alert" className="mt-3 text-danger">{error.message}</p>}
      <TipList tips={tips?.filter((tip) => !tip.sorted) ?? []} showTopics />
    </section>
  )
}
