import type { Envelope, ExtensionProblem, FromExtension, ToExtension } from '../../../shared/extension-messages.ts'

const PROBLEMS: Record<ExtensionProblem, string> = {
  'logged-out': 'You’re logged out of Canvas. Log in there, then try again.',
  'no-canvas': 'Open Canvas, click the extension, and choose “Use this Canvas”.',
  'no-permission': 'The extension isn’t allowed to read Canvas. Click it on your Canvas page to allow it again.',
  unreachable: 'Your classes couldn’t be read. Check that the site you chose is your school’s Canvas, then try again.',
}

/** Asks the extension something. Silence means that it isn't installed. */
export function askExtension(message: ToExtension, timeout: number): Promise<FromExtension> {
  return new Promise((resolve, reject) => {
    const id = crypto.randomUUID()
    const timer = setTimeout(() => {
      window.removeEventListener('message', receive)
      reject(new Error('The extension didn’t answer. Reload this page and try again.'))
    }, timeout)

    function receive(event: MessageEvent<Envelope | null>) {
      if (event.source !== window || event.data?.source !== 'learning-platform-extension' || event.data.id !== id) return
      clearTimeout(timer)
      window.removeEventListener('message', receive)
      const answer = event.data.message
      if (answer.type === 'error') reject(new Error(PROBLEMS[answer.reason]))
      else resolve(answer)
    }

    window.addEventListener('message', receive)
    const question: Envelope = { source: 'learning-platform-site', id, message }
    window.postMessage(question, location.origin)
  })
}

/** The extension runs in Chrome and Edge, but not on phones. */
export function canRunExtension() {
  return /Chrome\//.test(navigator.userAgent) && !/Android|Mobile/.test(navigator.userAgent)
}

export function isOlder(version: string, than: string) {
  const [a, b] = [version, than].map((text) => text.split('.').map(Number))
  const index = b.findIndex((part, i) => part !== (a[i] ?? 0))
  return index !== -1 && (a[index] ?? 0) < b[index]
}
