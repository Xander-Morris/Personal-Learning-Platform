import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, vi } from 'vitest'

// jsdom has no locks. In a test there is only one tab, so the lock is always free.
Object.defineProperty(navigator, 'locks', {
  value: { request: async (_name: string, _options: unknown, run: (lock: object) => unknown) => run({}) },
})

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})
