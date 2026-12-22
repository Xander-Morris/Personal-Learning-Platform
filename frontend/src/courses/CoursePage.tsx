import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { NavLink, useNavigate, useParams } from 'react-router'
import { fetchCourse, removeCourse, type Course } from '../api/courses.ts'
import { timeAgo } from '../format.ts'
import { Announcements, Assignments, Files, Modules, Pages, Syllabus } from './sections.tsx'

interface Section {
  path: string
  title: string
  count?: (course: Course) => number
  isEmpty: (course: Course) => boolean
  Content: (props: { course: Course }) => ReactNode
}

/** The parts of a class page, in the order of its menu. */
const SECTIONS: Section[] = [
  list('modules', 'Modules', Modules),
  list('assignments', 'Assignments', Assignments),
  list('announcements', 'Announcements', Announcements),
  list('files', 'Files', Files),
  list('pages', 'Pages', Pages),
  { path: 'syllabus', title: 'Syllabus', isEmpty: (course) => !course.syllabusHtml, Content: Syllabus },
]

function list(
  path: 'modules' | 'assignments' | 'announcements' | 'files' | 'pages',
  title: string,
  Content: Section['Content'],
): Section {
  return { path, title, count: (course) => course[path].length, isEmpty: (course) => course[path].length === 0, Content }
}

export default function CoursePage() {
  const { courseId = '', section = 'modules' } = useParams()
  const { data: course, error } = useQuery({
    queryKey: ['course', courseId],
    queryFn: () => fetchCourse(courseId),
  })

  if (error) return <p role="alert">{error.message}</p>
  if (course === undefined) return null
  const current = SECTIONS.find(({ path }) => path === section)
  if (!course || !current) {
    return <h1 className="text-3xl font-semibold tracking-tight">{course ? 'Page not found' : 'Class not found'}</h1>
  }

  return (
    <>
      <h1 className="text-3xl font-semibold tracking-tight text-balance">{course.name}</h1>
      <div className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-2 text-ink-soft">
        {course.termName && <span>{course.termName}</span>}
        <span>Synced {timeAgo(course.syncedAt)}</span>
        <a href={course.canvasUrl} target="_blank" rel="noreferrer" className="link">
          Open in Canvas
        </a>
        <RemoveButton course={course} />
      </div>
      <nav aria-label="Class sections" className="mt-8 flex flex-wrap gap-x-6 border-b border-line/40">
        {SECTIONS.map(({ path, title, count }) => (
          <NavLink
            key={path}
            to={`/classes/${course.id}${path === 'modules' ? '' : `/${path}`}`}
            end
            className="-mb-px border-b-3 border-transparent py-2 font-medium aria-[current=page]:border-ink"
          >
            {title}
            {count && <span className="ml-1.5 text-sm font-normal text-ink-soft">{count(course)}</span>}
          </NavLink>
        ))}
      </nav>
      <div className="mt-8">
        {current.isEmpty(course) ? (
          <p className="text-ink-soft">
            Nothing was imported here. Your teacher may not use this part, or may have hidden it. You can{' '}
            <a href={course.canvasUrl} target="_blank" rel="noreferrer" className="link">
              check in Canvas
            </a>
            .
          </p>
        ) : (
          <current.Content course={course} />
        )}
      </div>
    </>
  )
}

function RemoveButton({ course }: { course: Course }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const remove = useMutation({
    mutationFn: () => removeCourse(course.id),
    onSuccess: async () => {
      await navigate('/')
      queryClient.removeQueries({ queryKey: ['course', course.id] })
      await queryClient.invalidateQueries({ queryKey: ['courses'] })
    },
  })

  return (
    <>
      <button
        type="button"
        className="link"
        disabled={remove.isPending}
        onClick={() => {
          const question = `Remove ${course.name} and its files from this site? Canvas is not affected, and you can sync the class again later.`
          if (window.confirm(question)) remove.mutate()
        }}
      >
        Remove class
      </button>
      {remove.error && (
        <span role="alert" className="text-danger">
          {remove.error.message}
        </span>
      )}
    </>
  )
}
