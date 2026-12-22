import { useMutation, useQueryClient } from '@tanstack/react-query'
import { abandonSync, createSync } from '../api/canvas.ts'
import { askExtension } from './extension.ts'

export interface ChosenCourse {
  canvasId: string
  name: string
}

export function useStartSync(canvasOrigin: string | null, onStarted?: () => void) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (courses: ChosenCourse[]) => {
      const { token } = await createSync(canvasOrigin!, courses.map((course) => course.canvasId))
      try {
        await askExtension({ type: 'start-sync', token, courses }, 10_000)
      } catch (error) {
        await abandonSync(token)
        throw error
      }
    },
    onSuccess: onStarted,
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['canvas'] }),
  })
}
