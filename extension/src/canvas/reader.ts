import type { CourseChoice } from '../../../shared/extension-messages.ts'
import { CanvasError, type CanvasClient, type CanvasList, type CanvasProblem } from './client.ts'
import { findLinks } from './links.ts'
import type { CourseUpload, FileUpload, ModuleUpload, PageUpload } from './upload.ts'

/** The backend has the same limit, in application.properties. */
const MAX_FILE_BYTES = 100 * 1024 * 1024

const REASONS: Record<CanvasProblem, string> = {
  refused: 'Canvas refused access',
  'not-found': 'Canvas could not find it',
  unreachable: 'It could not be downloaded',
  unexpected: 'Canvas sent an answer that made no sense',
  'logged-out': 'You are logged out of Canvas',
}

export interface Skipped {
  part: string
  reason: string
}

export interface CourseReading {
  upload: CourseUpload
  /** Where to download each file, by its Canvas ID. */
  downloads: Record<string, string>
  skipped: Skipped[]
}

// The parts of Canvas's answers that are used here.
interface CanvasCourse {
  id: string
  name?: string
  course_code?: string
  start_at?: string | null
  end_at?: string | null
  term?: { name?: string; start_at?: string | null; end_at?: string | null }
  syllabus_body?: string | null
}
interface CanvasModuleItem {
  id: string
  title: string
  type: string
  content_id?: string
  page_url?: string
  html_url?: string
  external_url?: string
  position: number
  indent?: number
}
interface CanvasModule {
  id: string
  name: string
  position: number
  items?: CanvasModuleItem[]
  /** Set here, not by Canvas: some of the items could not be read. */
  hasMissingItems?: boolean
}
interface CanvasAssignment {
  id: string
  name: string
  description?: string | null
  due_at?: string | null
  points_possible?: number | null
  submission?: { score?: number | null; submitted_at?: string | null; missing?: boolean; excused?: boolean | null }
  locked_for_user?: boolean
  html_url: string
}
interface CanvasAnnouncement {
  id: string
  title: string
  message?: string | null
  posted_at?: string | null
  locked_for_user?: boolean
  html_url: string
}
interface CanvasPage {
  page_id: string
  url: string
  title: string
  body?: string | null
  html_url: string
  updated_at?: string | null
  locked_for_user?: boolean
}
interface CanvasFile {
  id: string
  display_name: string
  'content-type'?: string
  size?: number
  updated_at?: string | null
  url?: string
  locked_for_user?: boolean
}

export function describeProblem(error: unknown): string {
  return error instanceof CanvasError ? REASONS[error.reason] : 'Something went wrong'
}

export async function listCourses(client: CanvasClient, now: Date): Promise<CourseChoice[]> {
  const { items, problem } = await client.list<CanvasCourse>('courses?enrollment_state=active&include[]=term&per_page=50')
  if (problem && items.length === 0) throw new CanvasError(problem)

  return Promise.all(
    items
      // Canvas sends only an ID for a class that is closed to you.
      .filter((course) => course.name)
      .map(async (course) => {
        const end = course.end_at ?? course.term?.end_at
        return {
          canvasId: course.id,
          name: course.name!,
          code: course.course_code ?? '',
          termName: course.term?.name ?? null,
          current: end ? new Date(end) > now : await hasRecentWork(client, course.id, now),
        }
      }),
  )
}

/** Decides for a class without an end date: is anything due from 30 days ago onwards? */
async function hasRecentWork(client: CanvasClient, canvasId: string, now: Date) {
  const day = (offset: number) => new Date(now.getTime() + offset * 86_400_000).toISOString().slice(0, 10)
  const query = `type=assignment&context_codes[]=course_${canvasId}&start_date=${day(-30)}&end_date=${day(365)}&per_page=1`
  try {
    return (await client.get<unknown[]>(`calendar_events?${query}`)).length > 0
  } catch (error) {
    if (error instanceof CanvasError && error.reason !== 'logged-out') return false
    throw error
  }
}

/**
 * Reads one class. Many classes hide their full lists of files and pages, so both are also
 * collected from the modules and from links in everything that was read.
 */
export async function readCourse(client: CanvasClient, canvasId: string): Promise<CourseReading> {
  const base = `courses/${canvasId}`
  const courseUrl = `${client.origin}/${base}`
  const skipped: Skipped[] = []
  const failed = { pages: false, files: false }

  const course = await client.get<CanvasCourse>(`${base}?include[]=syllabus_body&include[]=term`)
  const [modules, assignments, announcements, pageList, fileList] = await Promise.all([
    readModules(client, base, skipped),
    client.list<CanvasAssignment>(`${base}/assignments?include[]=submission&per_page=50`),
    client.list<CanvasAnnouncement>(`${base}/discussion_topics?only_announcements=true&per_page=50`),
    client.list<CanvasPage>(`${base}/pages?include[]=body&per_page=50`),
    client.list<CanvasFile>(`${base}/files?per_page=50`),
  ])
  reportSection('Modules', modules, skipped)
  reportSection('Assignments', assignments, skipped)
  reportSection('Announcements', announcements, skipped)

  // What to look for, with a name to show if it can't be opened.
  const fileNames = new Map<string, string>()
  const pageNames = new Map<string, string>()
  const collect = (html?: string | null) => {
    const { fileIds, pageSlugs } = findLinks(html ?? '', canvasId)
    for (const id of fileIds) if (!fileNames.has(id)) fileNames.set(id, `Linked file ${id}`)
    for (const slug of pageSlugs) if (!pageNames.has(slug)) pageNames.set(slug, `Page "${slug}"`)
  }
  collect(course.syllabus_body)
  for (const item of modules.items.flatMap((module) => module.items ?? [])) {
    if (item.type === 'File' && item.content_id) fileNames.set(item.content_id, item.title)
    if (item.type === 'Page' && item.page_url) pageNames.set(item.page_url, item.title)
  }
  for (const { description } of assignments.items) collect(description)
  for (const { message } of announcements.items) collect(message)

  const pages = await readPages(client, base, pageList.items, pageNames, collect, skipped, () => (failed.pages = true))
  const files = await readFiles(client, base, fileList.items, fileNames, skipped, () => (failed.files = true))

  // A part that wasn't seen could have led to more files and pages. Only call those complete when nothing
  // was missed, because the backend deletes whatever is absent from a complete list.
  const sawAllSections =
    [modules, assignments, announcements].every((section) => section.complete) &&
    !modules.items.some((module) => module.hasMissingItems) &&
    ![...assignments.items, ...announcements.items].some((item) => item.locked_for_user)
  const sawAllPages = sawAllSections && !failed.pages && ![...pages.values()].some((page) => page.locked_for_user)

  return {
    upload: {
      name: course.name ?? canvasId,
      code: course.course_code ?? '',
      termName: course.term?.name ?? null,
      startsAt: course.start_at ?? course.term?.start_at ?? null,
      endsAt: course.end_at ?? course.term?.end_at ?? null,
      canvasUrl: courseUrl,
      syllabusHtml: visibleText(course.syllabus_body),
      modules: { complete: modules.complete, items: modules.items.map((module) => toModule(module, pages)) },
      assignments: {
        complete: assignments.complete,
        items: assignments.items.map((item) => ({
          canvasId: item.id,
          name: item.name,
          descriptionHtml: visibleText(item.description, item.locked_for_user),
          dueAt: item.due_at ?? null,
          points: item.points_possible ?? null,
          score: item.submission?.score ?? null,
          submittedAt: item.submission?.submitted_at ?? null,
          missing: item.submission?.missing ?? false,
          excused: item.submission?.excused ?? false,
          url: item.html_url,
        })),
      },
      pages: {
        complete: pageList.complete && sawAllPages,
        items: [...new Map([...pageList.items, ...pages.values()].map((page) => [page.page_id, page])).values()].map(toPage),
      },
      announcements: {
        complete: announcements.complete,
        items: announcements.items.map((item) => ({
          canvasId: item.id,
          title: item.title,
          bodyHtml: visibleText(item.message, item.locked_for_user),
          postedAt: item.posted_at ?? null,
          url: item.html_url,
        })),
      },
      files: { complete: fileList.complete && sawAllPages && !failed.files, items: files.map((file) => toFile(file, courseUrl)) },
    },
    downloads: Object.fromEntries(
      files.filter((file) => !whyNotDownloaded(file)).map((file) => [file.id, file.url!]),
    ),
    skipped,
  }
}

async function readModules(client: CanvasClient, base: string, skipped: Skipped[]): Promise<CanvasList<CanvasModule>> {
  const modules = await client.list<CanvasModule>(`${base}/modules?include[]=items&per_page=50`)
  // Canvas leaves the items out of a very long module.
  await Promise.all(
    modules.items
      .filter((module) => !module.items)
      .map(async (module) => {
        const items = await client.list<CanvasModuleItem>(`${base}/modules/${module.id}/items?per_page=50`)
        module.items = items.items
        module.hasMissingItems = !items.complete
        reportSection(module.name, items, skipped)
      }),
  )
  return modules
}

/** Returns pages by the name in their address. Pages can link to more pages, so it repeats until none are new. */
async function readPages(
  client: CanvasClient,
  base: string,
  listed: CanvasPage[],
  names: Map<string, string>,
  collect: (html?: string | null) => void,
  skipped: Skipped[],
  onFailure: () => void,
) {
  const pages = new Map<string, CanvasPage>()
  const tried = new Set<string>()
  for (const page of listed) {
    // Some Canvas versions leave the text out of the list, so fetch those pages one by one.
    if (page.body === undefined) names.set(page.url, page.title)
    else {
      pages.set(page.url, page)
      tried.add(page.url)
      collect(page.body)
    }
  }

  for (;;) {
    const wanted = [...names].filter(([slug]) => !tried.has(slug))
    if (wanted.length === 0) return pages
    await Promise.all(
      wanted.map(async ([slug, name]) => {
        tried.add(slug)
        const page = await attempt(name, skipped, () =>
          client.get<CanvasPage>(`${base}/pages/${encodeURIComponent(slug)}`),
        )
        if (!page) return onFailure()
        if (page.locked_for_user) skipped.push({ part: page.title, reason: 'Locked in Canvas' })
        // An old address can lead to a page that has since been renamed.
        const known = [...pages.values()].find((other) => other.page_id === page.page_id)
        pages.set(slug, known ?? page)
        collect(page.body)
      }),
    )
  }
}

async function readFiles(
  client: CanvasClient,
  base: string,
  listed: CanvasFile[],
  names: Map<string, string>,
  skipped: Skipped[],
  onFailure: () => void,
) {
  const files = new Map(listed.map((file) => [file.id, file]))
  const found = await Promise.all(
    [...names]
      .filter(([id]) => !files.has(id))
      .map(([id, name]) => attempt(name, skipped, () => client.get<CanvasFile>(`${base}/files/${id}`))),
  )
  for (const file of found) {
    if (file) files.set(file.id, file)
    else onFailure()
  }

  for (const file of files.values()) {
    const reason = whyNotDownloaded(file)
    if (reason) skipped.push({ part: file.display_name, reason })
  }
  return [...files.values()]
}

/** One thing that can't be opened shouldn't stop the rest, but a lost login should. */
async function attempt<T>(part: string, skipped: Skipped[], read: () => Promise<T>): Promise<T | undefined> {
  try {
    return await read()
  } catch (error) {
    if (!(error instanceof CanvasError) || error.reason === 'logged-out') throw error
    skipped.push({ part, reason: describeProblem(error) })
  }
}

function reportSection(part: string, { problem }: CanvasList<unknown>, skipped: Skipped[]) {
  if (problem) skipped.push({ part, reason: REASONS[problem] })
}

/** Null means that Canvas didn't show the text. Then the backend keeps the copy it already has. */
function visibleText(html: string | null | undefined, isLocked = false) {
  return html || (html === '' && !isLocked) ? html : null
}

function whyNotDownloaded(file: CanvasFile) {
  if (file.locked_for_user || !file.url) return 'Locked in Canvas'
  if ((file.size ?? 0) > MAX_FILE_BYTES) return 'Larger than 100 MB'
}

function toModule(module: CanvasModule, pages: Map<string, CanvasPage>): ModuleUpload {
  return {
    canvasId: module.id,
    name: module.name,
    position: module.position,
    itemsComplete: !module.hasMissingItems,
    items: (module.items ?? []).map((item) => ({
      canvasId: item.id,
      title: item.title,
      type: item.type,
      contentId: (item.page_url ? pages.get(item.page_url)?.page_id : item.content_id) ?? null,
      url: item.external_url ?? item.html_url ?? null,
      position: item.position,
      indent: item.indent ?? 0,
    })),
  }
}

function toPage(page: CanvasPage): PageUpload {
  return {
    canvasId: page.page_id,
    title: page.title,
    bodyHtml: visibleText(page.body, page.locked_for_user),
    url: page.html_url,
    updatedAt: page.updated_at ?? null,
  }
}

function toFile(file: CanvasFile, courseUrl: string): FileUpload {
  return {
    canvasId: file.id,
    name: file.display_name,
    contentType: file['content-type'] ?? null,
    size: file.size ?? 0,
    updatedAt: file.updated_at ?? null,
    url: `${courseUrl}/files/${file.id}`,
  }
}
