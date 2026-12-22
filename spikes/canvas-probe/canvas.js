const MAX_TEST_FILE = 20 * 1024 * 1024

/** Sends one read-only request, using the login the browser already has. */
async function getPage(url) {
  let response
  try {
    response = await fetch(url, { credentials: 'include', headers: { Accept: 'application/json' } })
  } catch {
    return { problem: 'blocked, or no connection' }
  }
  const text = await response.text()
  if (!response.ok) return { problem: `refused (${response.status})`, status: response.status }
  try {
    // Canvas can put this prefix in front of JSON it sends to a logged-in browser.
    return { data: JSON.parse(text.replace(/^while\(1\);/, '')), next: nextLink(response) }
  } catch {
    return { problem: 'not data (probably a login page)' }
  }
}

function nextLink(response) {
  const links = response.headers.get('Link') ?? ''
  return links.match(/<([^>]+)>\s*;\s*rel="next"/)?.[1]
}

async function getList(origin, path) {
  const items = []
  let url = `${origin}/api/v1/${path}`
  while (url) {
    // Never follow a link away from the Canvas address that was approved.
    if (new URL(url).origin !== origin) return { items, problem: 'next page is on another site' }
    const { data, next, problem } = await getPage(url)
    if (problem) return { items, problem }
    if (!Array.isArray(data)) return { items, problem: 'unexpected answer' }
    items.push(...data)
    url = next
  }
  return { items }
}

async function tryDownload(file) {
  try {
    const response = await fetch(file.url, { credentials: 'include' })
    const { size } = await response.blob()
    const isWebPage = response.headers.get('Content-Type')?.includes('text/html')
    const works = response.ok && size > 0 && (!file.size || size === file.size) && !isWebPage
    const host = new URL(response.url).host
    return `${works ? 'WORKS' : 'FAILED'}: status ${response.status}, ${size} of ${file.size ?? '?'} bytes, from ${host}`
  } catch {
    return 'FAILED: blocked, probably because the file is on a site this test has no access to'
  }
}

/** Returns a report without class names, file names or personal details, so it is safe to share. */
export async function probe(origin, onProgress = () => {}) {
  const lines = []
  const login = await getPage(`${origin}/api/v1/users/self`)
  if (login.problem) {
    lines.push(`Login: FAILED, ${login.problem}`)
    if (login.status === 401) lines.push('Log in to Canvas in another tab, then run this again.')
    return lines
  }
  lines.push('Login: WORKS')

  const courses = await getList(origin, 'courses?enrollment_state=active&include[]=syllabus_body&per_page=50')
  lines.push(`Classes: ${describe(courses)}`)

  let testFile
  for (const [index, course] of courses.items.entries()) {
    onProgress(`Reading class ${index + 1} of ${courses.items.length}`)
    const base = `courses/${course.id}`
    const parts = {
      modules: await getList(origin, `${base}/modules?include[]=items&per_page=50`),
      assignments: await getList(origin, `${base}/assignments?per_page=50`),
      announcements: await getList(origin, `${base}/discussion_topics?only_announcements=true&per_page=50`),
      pages: await getList(origin, `${base}/pages?per_page=50`),
      files: await getList(origin, `${base}/files?per_page=50`),
    }
    lines.push('', `Class ${index + 1}`, `  syllabus: ${course.syllabus_body ? 'yes' : 'empty or hidden'}`)
    for (const [name, result] of Object.entries(parts)) lines.push(`  ${name}: ${describe(result)}`)

    testFile ??= parts.files.items.find(isGoodTestFile) ?? (await findModuleFile(origin, parts.modules.items))
  }

  onProgress('Downloading one file')
  lines.push('', `File download: ${testFile ? await tryDownload(testFile) : 'NOT TESTED, no suitable file found'}`)
  return lines
}

function describe({ items, problem }) {
  return problem ? `${items.length} read, then ${problem}` : `${items.length}`
}

function isGoodTestFile(file) {
  return file.url && file.size > 0 && file.size <= MAX_TEST_FILE && !file['content-type']?.includes('html')
}

/** Files linked from a module often open even when a class hides its file list. */
async function findModuleFile(origin, modules) {
  const candidates = modules.flatMap((module) => module.items ?? []).filter((item) => item.type === 'File' && item.url)
  for (const item of candidates.slice(0, 5)) {
    if (new URL(item.url).origin !== origin) continue
    const { data } = await getPage(item.url)
    if (data && isGoodTestFile(data)) return data
  }
}
