// Clicking the icon gives access to this tab's address, which the test page then uses.
chrome.action.onClicked.addListener((tab) => {
  let origin = ''
  try {
    const url = new URL(tab.url)
    if (url.protocol === 'https:') origin = url.origin
  } catch {
    // Not a normal web page. The test page explains what to do.
  }
  chrome.tabs.create({ url: `probe.html?canvas=${encodeURIComponent(origin)}` })
})
