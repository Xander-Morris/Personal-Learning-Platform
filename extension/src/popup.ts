import { askForAccess, connectedCanvas } from './connection.ts'
import { SITE } from './site.ts'

const status = document.querySelector<HTMLParagraphElement>('#status')!
const connect = document.querySelector<HTMLButtonElement>('#connect')!
document.querySelector<HTMLAnchorElement>('#site')!.href = SITE

/** The address of the tab behind the popup, if it could be a Canvas site. */
async function currentOrigin() {
  const [tab] = await chrome.tabs.query({ active: true, currentWindow: true })
  return tab?.url?.startsWith('https://') ? new URL(tab.url).origin : null
}

async function show() {
  const [connected, current] = await Promise.all([connectedCanvas(), currentOrigin()])
  connect.hidden = !current || current === connected
  if (connected) {
    status.textContent = `Connected to ${new URL(connected).host}. Choose your classes on the learning platform.`
  } else {
    status.textContent = current
      ? `Read your classes from ${new URL(current).host}? This only reads, and never changes anything in Canvas.`
      : 'Open your school’s Canvas in this tab, then click the extension again.'
  }
  connect.onclick = async () => {
    if (current && (await askForAccess(current))) await show()
    else status.textContent = 'Your classes can’t be read without that permission.'
  }
}

void show()
