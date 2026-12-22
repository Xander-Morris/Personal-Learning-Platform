import { relayMessages } from './relay.ts'

// The browser loads this into our site only, as set in the manifest. It must be built into a single file.
relayMessages(window, (message) => chrome.runtime.sendMessage(message))
