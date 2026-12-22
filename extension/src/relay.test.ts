// @vitest-environment jsdom
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import type { FromExtension } from '../../shared/extension-messages.ts'
import { relayMessages } from './relay.ts'

const send = vi.fn(async (): Promise<FromExtension> => ({ type: 'started' }))
const reply = vi.spyOn(window, 'postMessage').mockImplementation(() => {})
let stop: () => void

beforeEach(() => {
  stop = relayMessages(window, send)
})
afterEach(() => {
  stop()
  vi.clearAllMocks()
})

const hello = { source: 'learning-platform-site', id: 'a', message: { type: 'hello' } }

async function receive(data: unknown, more: MessageEventInit = {}) {
  window.dispatchEvent(new MessageEvent('message', { data, source: window, origin: location.origin, ...more }))
  await new Promise((resolve) => setTimeout(resolve))
}

test('passes a question on and returns the answer with the same id', async () => {
  await receive(hello)

  expect(send).toHaveBeenCalledWith({ type: 'hello' })
  expect(reply).toHaveBeenCalledWith(
    { source: 'learning-platform-extension', id: 'a', message: { type: 'started' } },
    location.origin,
  )
})

test('ignores messages that are not from this page', async () => {
  await receive(hello, { origin: 'https://evil.example.com' })
  await receive(hello, { source: null })
  await receive({ ...hello, source: 'something-else' })
  await receive({ ...hello, source: 'learning-platform-extension' })
  await receive(null)

  expect(send).not.toHaveBeenCalled()
})

test('stays silent when the extension was reloaded', async () => {
  send.mockRejectedValueOnce(new Error('Extension context invalidated.'))

  await receive(hello)

  expect(reply).not.toHaveBeenCalled()
})
