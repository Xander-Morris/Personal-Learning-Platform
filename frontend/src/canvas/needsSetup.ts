import type { Canvas } from '../api/canvas.ts'
import type { Extension } from './useExtension.ts'

/** Whether something is left to set up. A browser without the extension is fine once Canvas was read elsewhere. */
export function needsSetup({ status, canvasOrigin }: Extension, canvas: Canvas) {
  if (status === 'checking') return false
  return status === 'outdated' || (!canvas.origin && (status === 'missing' || !canvasOrigin))
}
