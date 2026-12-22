import type { Envelope, FromExtension, ToExtension } from '../../shared/extension-messages.ts'

/** Carries messages between our web page and the extension. Returns a function that stops it. */
export function relayMessages(page: Window, send: (message: ToExtension) => Promise<FromExtension>) {
  async function receive(event: MessageEvent<Envelope | null>) {
    // Any site or frame can post a message, so accept only what this very page sent.
    if (event.source !== page || event.origin !== page.location.origin) return
    if (event.data?.source !== 'learning-platform-site') return
    const { id, message } = event.data
    try {
      const answer: Envelope = { source: 'learning-platform-extension', id, message: await send(message) }
      page.postMessage(answer, page.location.origin)
    } catch {
      // The extension was removed or reloaded. Silence tells the page that it isn't there.
    }
  }

  page.addEventListener('message', receive)
  return () => page.removeEventListener('message', receive)
}
