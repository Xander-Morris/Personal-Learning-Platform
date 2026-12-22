import { probe } from './canvas.js'

// Where Canvas keeps uploaded files.
const FILE_HOSTS = 'https://*.inscloudgate.net/*'

const find = (id) => document.getElementById(id)
const canvas = new URLSearchParams(location.search).get('canvas')

if (canvas) {
  find('intro').textContent =
    `This reads your classes on ${new URL(canvas).host} and downloads one file into memory to check that it works. ` +
    'It changes nothing in Canvas and sends nothing anywhere.'
} else {
  find('intro').textContent = 'Open Canvas in a tab first, then click this extension while you are looking at it.'
  find('run').hidden = true
}

find('run').addEventListener('click', async () => {
  const status = find('status')
  const allowed = await chrome.permissions.request({ origins: [`${canvas}/*`, FILE_HOSTS] })
  if (!allowed) {
    status.textContent = 'The test needs that permission to read Canvas.'
    return
  }

  find('run').disabled = true
  try {
    const lines = await probe(canvas, (message) => (status.textContent = message))
    find('report').textContent = lines.join('\n')
    find('report').hidden = find('copy').hidden = false
    status.textContent = 'Done. The report leaves out class names, file names and your details.'
  } catch (error) {
    status.textContent = `The test itself broke: ${error.message}`
  } finally {
    find('run').disabled = false
  }
})

find('copy').addEventListener('click', async () => {
  await navigator.clipboard.writeText(find('report').textContent)
  find('copy').textContent = 'Copied'
})
