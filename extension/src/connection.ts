/** Where Canvas keeps uploaded files. */
const FILE_HOSTS = 'https://*.inscloudgate.net/*'

const permissions = (origin: string) => ({ origins: [`${origin}/*`, FILE_HOSTS] })

/** The chosen Canvas address, as long as the browser still allows access to it. */
export async function connectedCanvas(): Promise<string | null> {
  const { canvasOrigin } = await chrome.storage.local.get<{ canvasOrigin?: string }>('canvasOrigin')
  return canvasOrigin && (await chrome.permissions.contains(permissions(canvasOrigin))) ? canvasOrigin : null
}

/** Must be called directly from a click, or the browser refuses to ask. */
export async function askForAccess(origin: string): Promise<boolean> {
  // Not awaited: waiting here would use up the click. Saved first because asking can close the popup.
  void chrome.storage.local.set({ requestedOrigin: origin })
  const allowed = await chrome.permissions.request(permissions(origin))
  if (allowed) await finishConnecting()
  return allowed
}

/** Runs in the popup, and in the background in case the popup has closed. */
export async function finishConnecting() {
  const { requestedOrigin } = await chrome.storage.local.get<{ requestedOrigin?: string }>('requestedOrigin')
  if (!requestedOrigin || !(await chrome.permissions.contains(permissions(requestedOrigin)))) return
  await chrome.storage.local.set({ canvasOrigin: requestedOrigin })
  await chrome.storage.local.remove('requestedOrigin')
}
