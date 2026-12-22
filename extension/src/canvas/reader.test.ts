import { afterEach, expect, test, vi } from 'vitest'
import { CANVAS, fakeCanvas, loggedOut, refused } from '../test/fakeCanvas.ts'
import { CanvasClient } from './client.ts'
import { listCourses, readCourse } from './reader.ts'

const client = () => new CanvasClient(CANVAS, async () => {})
const now = new Date('2026-12-21T12:00:00Z')

afterEach(() => vi.unstubAllGlobals())

const file = (id: string, more = {}) => ({
  id,
  display_name: `File ${id}.pdf`,
  'content-type': 'application/pdf',
  size: 100,
  updated_at: '2026-12-01T00:00:00Z',
  url: `${CANVAS}/files/${id}/download?verifier=v`,
  ...more,
})

const page = (id: string, slug: string, body = '') => ({
  page_id: id,
  url: slug,
  title: `Page ${id}`,
  body,
  html_url: `${CANVAS}/courses/1/pages/${slug}`,
  updated_at: null,
})

/** A class that refuses its Files and Pages lists, like most in the real test. */
const typical = {
  'courses/1': {
    id: '1',
    name: 'Calculus I',
    course_code: 'MAT 265',
    term: { name: 'Spring 2027' },
    syllabus_body: '<a href="/courses/1/files/10">Syllabus</a>',
  },
  'courses/1/modules': [
    {
      id: '50',
      name: 'Week 1',
      position: 1,
      items: [
        { id: '51', title: 'Slides', type: 'File', content_id: '11', html_url: `${CANVAS}/m/51`, position: 1, indent: 0 },
        { id: '52', title: 'Notes', type: 'Page', page_url: 'notes', html_url: `${CANVAS}/m/52`, position: 2, indent: 1 },
        { id: '53', title: 'Video', type: 'ExternalUrl', external_url: 'https://video.example.com', position: 3, indent: 0 },
      ],
    },
  ],
  'courses/1/assignments': [
    {
      id: '60',
      name: 'Homework',
      description: '<a href="/courses/1/files/11">Same slides</a><a href="/courses/1/files/12">Data</a>',
      due_at: null,
      points_possible: 10,
      html_url: `${CANVAS}/courses/1/assignments/60`,
    },
  ],
  'courses/1/discussion_topics': [
    { id: '70', title: 'Hi', message: '<a href="/courses/1/files/13">x</a>', posted_at: '2026-12-01T00:00:00Z', html_url: `${CANVAS}/a/70` },
  ],
  'courses/1/pages': refused(404),
  'courses/1/files': refused(403),
  'courses/1/pages/notes': page('80', 'notes', '<a href="/courses/1/pages/more">More</a>'),
  'courses/1/pages/more': page('81', 'more', '<a href="/courses/1/files/14">x</a><a href="/courses/1/pages/notes">Back</a>'),
  ...Object.fromEntries(['10', '11', '12', '13', '14'].map((id) => [`courses/1/files/${id}`, file(id)])),
}

test('finds the classes that are running now', async () => {
  const course = (id: string, end_at: string | null, termEnd: string | null) => ({
    id, name: `Class ${id}`, course_code: `C${id}`, end_at, term: { name: 'Term', end_at: termEnd },
  })
  const recentWork = (id: string) =>
    `calendar_events?type=assignment&context_codes[]=course_${id}&start_date=2026-11-21&end_date=2027-12-21&per_page=1`
  fakeCanvas({
    courses: [
      course('1', null, '2027-05-01T00:00:00Z'),
      course('2', null, '2025-05-01T00:00:00Z'),
      course('3', null, null),
      course('4', '2026-12-01T00:00:00Z', '2027-05-01T00:00:00Z'),
      { id: '5', access_restricted_by_date: true },
      course('6', null, null),
      course('7', null, null),
    ],
    [recentWork('3')]: [{ id: 'assignment_9' }],
    [recentWork('6')]: [],
    [recentWork('7')]: refused(),
  })

  const courses = await listCourses(client(), now)

  expect(courses.map(({ canvasId, current }) => [canvasId, current])).toEqual([
    ['1', true], ['2', false], ['3', true], ['4', false], ['6', false], ['7', false],
  ])
  expect(courses[0]).toMatchObject({ name: 'Class 1', code: 'C1', termName: 'Term' })
})

test('reports a class list it could not read', async () => {
  fakeCanvas({ courses: refused() })

  await expect(listCourses(client(), now)).rejects.toMatchObject({ reason: 'refused' })
})

test('finds files and pages in a class that hides its lists', async () => {
  fakeCanvas(typical)

  const { upload, downloads, skipped } = await readCourse(client(), '1')

  expect(upload).toMatchObject({ name: 'Calculus I', code: 'MAT 265', termName: 'Spring 2027', canvasUrl: `${CANVAS}/courses/1` })
  expect(upload.files.items.map((item) => item.canvasId).sort()).toEqual(['10', '11', '12', '13', '14'])
  expect(upload.pages.items.map((item) => item.canvasId).sort()).toEqual(['80', '81'])
  expect(upload.files.complete).toBe(false)
  expect(upload.pages.complete).toBe(false)
  expect(upload.modules.complete).toBe(true)
  expect(downloads['11']).toBe(`${CANVAS}/files/11/download?verifier=v`)
  expect(Object.keys(downloads)).toHaveLength(5)
  expect(skipped).toEqual([])
})

test('describes modules, assignments and announcements', async () => {
  fakeCanvas(typical)

  const { upload } = await readCourse(client(), '1')

  expect(upload.modules.items[0].items).toEqual([
    { canvasId: '51', title: 'Slides', type: 'File', contentId: '11', url: `${CANVAS}/m/51`, position: 1, indent: 0 },
    { canvasId: '52', title: 'Notes', type: 'Page', contentId: '80', url: `${CANVAS}/m/52`, position: 2, indent: 1 },
    { canvasId: '53', title: 'Video', type: 'ExternalUrl', contentId: null, url: 'https://video.example.com', position: 3, indent: 0 },
  ])
  expect(upload.assignments.items[0]).toMatchObject({ canvasId: '60', name: 'Homework', dueAt: null, points: 10 })
  expect(upload.announcements.items[0]).toMatchObject({ canvasId: '70', title: 'Hi', postedAt: '2026-12-01T00:00:00Z' })
  expect(upload.files.items[0]).toMatchObject({ name: 'File 10.pdf', size: 100, url: `${CANVAS}/courses/1/files/10` })
})

test('uses the lists when the class allows them', async () => {
  const requests = fakeCanvas({ ...typical, 'courses/1/files': [file('11'), file('90')], 'courses/1/pages': [page('80', 'notes')] })

  const { upload } = await readCourse(client(), '1')

  expect(upload.files.complete).toBe(true)
  expect(upload.pages.complete).toBe(true)
  expect(upload.files.items.map((item) => item.canvasId)).toContain('90')
  expect(requests.filter(({ url }) => url.endsWith('/files/11'))).toHaveLength(0)
})

test('fetches the items of a module that is too long to be listed whole', async () => {
  fakeCanvas({
    ...typical,
    'courses/1/modules': [{ id: '50', name: 'Week 1', position: 1 }],
    'courses/1/modules/50/items': [{ id: '51', title: 'Slides', type: 'File', content_id: '11', position: 1, indent: 0 }],
  })

  const { upload } = await readCourse(client(), '1')

  expect(upload.modules.items[0].items).toHaveLength(1)
})

test('lists what could not be opened, and keeps the rest', async () => {
  fakeCanvas({
    ...typical,
    'courses/1/files/11': refused(403),
    'courses/1/files/12': file('12', { locked_for_user: true, url: '' }),
    'courses/1/files/13': file('13', { size: 104857601 }),
    'courses/1/pages/more': refused(404),
  })

  const { upload, downloads, skipped } = await readCourse(client(), '1')

  expect(skipped).toHaveLength(4)
  expect(skipped).toEqual(
    expect.arrayContaining([
      { part: 'Slides', reason: 'Canvas refused access' },
      { part: 'File 12.pdf', reason: 'Locked in Canvas' },
      { part: 'File 13.pdf', reason: 'Larger than 100 MB' },
      { part: 'Page "more"', reason: 'Canvas could not find it' },
    ]),
  )
  // Locked and large files are still shown, with a link to Canvas.
  expect(upload.files.items.map((item) => item.canvasId).sort()).toEqual(['10', '12', '13'])
  expect(Object.keys(downloads)).toEqual(['10'])
})

test('reports a refused main section, and does not call it complete', async () => {
  fakeCanvas({ ...typical, 'courses/1/assignments': refused() })

  const { upload, skipped } = await readCourse(client(), '1')

  expect(upload.assignments).toEqual({ complete: false, items: [] })
  expect(skipped).toEqual([{ part: 'Assignments', reason: 'Canvas refused access' }])
})

test('stops at once when the login has ended', async () => {
  fakeCanvas({ ...typical, 'courses/1/files/12': loggedOut })

  await expect(readCourse(client(), '1')).rejects.toMatchObject({ reason: 'logged-out' })
})

/** A class that shows its lists, so the backend may delete what is missing from them. */
const open = { ...typical, 'courses/1/files': [file('11')], 'courses/1/pages': [page('80', 'notes')] }

test('does not call files complete when a linked one could not be read', async () => {
  fakeCanvas({ ...open, 'courses/1/files/12': refused() })

  const { upload } = await readCourse(client(), '1')

  expect(upload.files.complete).toBe(false)
  expect(upload.pages.complete).toBe(true)
})

test('does not call files or pages complete when a section that links to them was refused', async () => {
  fakeCanvas({ ...open, 'courses/1/assignments': refused() })

  const { upload } = await readCourse(client(), '1')

  expect(upload.files.complete).toBe(false)
  expect(upload.pages.complete).toBe(false)
})

test('keeps a listed page whose text could not be read', async () => {
  const { body: _, ...listed } = page('80', 'notes')
  fakeCanvas({ ...open, 'courses/1/pages': [listed], 'courses/1/pages/notes': refused() })

  const { upload } = await readCourse(client(), '1')

  expect(upload.pages.complete).toBe(false)
  expect(upload.pages.items).toEqual([expect.objectContaining({ canvasId: '80', bodyHtml: null })])
})

test('tells hidden text apart from empty text', async () => {
  const { body: _, ...locked } = page('80', 'notes')
  fakeCanvas({
    ...open,
    'courses/1/pages': [{ ...locked, locked_for_user: true }, page('82', 'empty', '')],
    'courses/1/pages/notes': { ...locked, locked_for_user: true },
    'courses/1/assignments': [{ id: '60', name: 'Homework', description: '', locked_for_user: true, html_url: 'x' }],
  })

  const { upload } = await readCourse(client(), '1')

  const bodies = Object.fromEntries(upload.pages.items.map((item) => [item.canvasId, item.bodyHtml]))
  expect(bodies).toEqual({ '80': null, '82': '' })
  expect(upload.assignments.items[0].descriptionHtml).toBeNull()
  // The hidden text could have linked to more files.
  expect(upload.files.complete).toBe(false)
})

test('says when the items of a long module could not all be read', async () => {
  fakeCanvas({ ...typical, 'courses/1/modules': [{ id: '50', name: 'Week 1', position: 1 }], 'courses/1/modules/50/items': refused() })

  const { upload } = await readCourse(client(), '1')

  expect(upload.modules.items[0]).toMatchObject({ itemsComplete: false, items: [] })
})

test('reads scores and what was handed in', async () => {
  const work = (id: string, submission?: object) => ({
    id, name: `Work ${id}`, description: '', points_possible: 10, html_url: `${CANVAS}/w/${id}`, submission,
  })
  const requests = fakeCanvas({
    ...typical,
    'courses/1/assignments': [
      work('1', { score: 6, submitted_at: '2026-12-02T00:00:00Z', missing: false, excused: false }),
      work('2', { score: null, submitted_at: '2026-12-03T00:00:00Z', missing: false, excused: null }),
      work('3', { score: null, submitted_at: null, missing: true, excused: false }),
      work('4', { score: null, submitted_at: null, missing: false, excused: true }),
      work('5'),
    ],
  })

  const { upload } = await readCourse(client(), '1')

  expect(requests.some(({ url }) => url.includes('/assignments?') && url.includes('include[]=submission'))).toBe(true)
  expect(upload.assignments.items.map(({ score, submittedAt, missing, excused }) => [score, submittedAt, missing, excused])).toEqual([
    [6, '2026-12-02T00:00:00Z', false, false],
    [null, '2026-12-03T00:00:00Z', false, false],
    [null, null, true, false],
    [null, null, false, true],
    [null, null, false, false],
  ])
})

test('uses the dates of the class, or else of its term', async () => {
  const term = { name: 'Spring 2027', start_at: '2027-01-11T00:00:00Z', end_at: '2027-05-01T00:00:00Z' }
  fakeCanvas({ ...typical, 'courses/1': { ...typical['courses/1'], term, start_at: null, end_at: '2027-03-01T00:00:00Z' } })

  const { upload } = await readCourse(client(), '1')

  expect([upload.startsAt, upload.endsAt]).toEqual(['2027-01-11T00:00:00Z', '2027-03-01T00:00:00Z'])
})
