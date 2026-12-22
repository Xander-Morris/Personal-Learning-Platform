import { useQuery } from '@tanstack/react-query'
import { version as siteVersion } from '../../../extension/package.json'
import type { CourseChoice } from '../../../shared/extension-messages.ts'
import { askExtension, isOlder } from './extension.ts'

export interface Extension {
  status: 'checking' | 'missing' | 'outdated' | 'ready'
  canvasOrigin: string | null
}

export function useExtension(): Extension {
  const { data } = useQuery({
    queryKey: ['extension'],
    queryFn: async (): Promise<Extension> => {
      const hello = await askExtension({ type: 'hello' }, 1000).catch(() => null)
      if (hello?.type !== 'hello') return { status: 'missing', canvasOrigin: null }
      const status = isOlder(hello.version, siteVersion) ? 'outdated' : 'ready'
      return { status, canvasOrigin: hello.canvasOrigin }
    },
    // Installing it and connecting Canvas happen in other tabs, so look again on every return to this one.
    refetchOnWindowFocus: 'always',
    staleTime: 0,
  })
  return data ?? { status: 'checking', canvasOrigin: null }
}

export async function listCanvasCourses(): Promise<CourseChoice[]> {
  const answer = await askExtension({ type: 'list-courses' }, 60_000)
  return answer.type === 'courses' ? answer.courses : []
}
