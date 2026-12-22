import type { ReactNode } from 'react'
import { fileDownloadUrl, type Course, type CourseFile, type ModuleItem } from '../api/courses.ts'
import { formatDateTime, formatSize, plural } from '../format.ts'

export function Modules({ course }: { course: Course }) {
  const files = new Map(course.files.map((file) => [file.canvasId, file]))
  return (
    <div className="grid max-w-3xl gap-10">
      {course.modules.map((module) => (
        <section key={module.id}>
          <h2 className="text-xl font-semibold tracking-tight">{module.name}</h2>
          <ul className="mt-3 grid gap-2">
            {module.items.map((item) => (
              <li key={item.id} style={{ paddingLeft: `${item.indent * 1.25}rem` }}>
                <ModuleLink item={item} course={course} files={files} />
              </li>
            ))}
          </ul>
        </section>
      ))}
    </div>
  )
}

function ModuleLink({ item, course, files }: { item: ModuleItem; course: Course; files: Map<string, CourseFile> }) {
  const file = item.type === 'File' && item.contentId ? files.get(item.contentId) : undefined
  if (file?.stored) {
    return (
      <a href={fileDownloadUrl(course.id, file.id)} className="link">
        {item.title}
      </a>
    )
  }
  if (!item.url) return <span className="font-medium">{item.title}</span>
  return <CanvasLink url={item.url}>{item.title}</CanvasLink>
}

export function Assignments({ course }: { course: Course }) {
  return (
    <Entries>
      {course.assignments.map((assignment) => (
        <Entry
          key={assignment.id}
          title={assignment.name}
          note={
            <>
              <span>{assignment.dueAt ? `Due ${formatDateTime(assignment.dueAt)}` : 'No due date'}</span>
              {assignment.points !== null && <span>, {plural(assignment.points, 'point')}</span>}
            </>
          }
          html={assignment.descriptionHtml}
          url={assignment.url}
        />
      ))}
    </Entries>
  )
}

export function Announcements({ course }: { course: Course }) {
  return (
    <Entries>
      {course.announcements.map((announcement) => (
        <Entry
          key={announcement.id}
          title={announcement.title}
          note={announcement.postedAt && formatDateTime(announcement.postedAt)}
          html={announcement.bodyHtml}
          url={announcement.url}
        />
      ))}
    </Entries>
  )
}

export function Pages({ course }: { course: Course }) {
  return (
    <Entries>
      {course.pages.map((page) => (
        <Entry key={page.id} title={page.title} html={page.bodyHtml} url={page.url} />
      ))}
    </Entries>
  )
}

export function Files({ course }: { course: Course }) {
  return (
    <ul className="max-w-3xl divide-y divide-line/40 border-y border-line/40">
      {course.files.map((file) => (
        <li key={file.id} className="flex flex-wrap items-baseline justify-between gap-x-6 py-3">
          {file.stored ? (
            <a href={fileDownloadUrl(course.id, file.id)} className="link wrap-anywhere">
              {file.name}
            </a>
          ) : (
            <CanvasLink url={file.url}>{file.name}</CanvasLink>
          )}
          <span className="text-sm text-ink-soft">
            {file.stored ? formatSize(file.size) : `${formatSize(file.size)}, only in Canvas`}
          </span>
        </li>
      ))}
    </ul>
  )
}

export function Syllabus({ course }: { course: Course }) {
  return <CourseHtml html={course.syllabusHtml!} />
}

function Entries({ children }: { children: ReactNode }) {
  return <div className="max-w-3xl divide-y divide-line/40 border-y border-line/40">{children}</div>
}

/** A title that opens to show its text. */
function Entry({ title, note, html, url }: { title: string; note?: ReactNode; html: string | null; url: string }) {
  return (
    <details className="py-3">
      <summary className="cursor-pointer">
        <span className="font-semibold">{title}</span>
        {note && <span className="block pl-4 text-sm text-ink-soft">{note}</span>}
      </summary>
      <div className="pt-4 pl-4">
        {html ? <CourseHtml html={html} /> : <p className="text-ink-soft">There is no text.</p>}
        <p className="mt-4">
          <CanvasLink url={url}>Open in Canvas</CanvasLink>
        </p>
      </div>
    </details>
  )
}

function CanvasLink({ url, children }: { url: string; children: ReactNode }) {
  return (
    <a href={url} target="_blank" rel="noreferrer" className="link wrap-anywhere">
      {children}
    </a>
  )
}

/** HtmlCleaner.java has already removed anything unsafe from this HTML. */
function CourseHtml({ html }: { html: string }) {
  return <div className="course-html" dangerouslySetInnerHTML={{ __html: html }} />
}
