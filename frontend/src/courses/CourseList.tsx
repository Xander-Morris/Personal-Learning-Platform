import { Link } from 'react-router'
import type { CourseSummary } from '../api/courses.ts'

export default function CourseList({ courses }: { courses: CourseSummary[] }) {
  return (
    <ul className="divide-y divide-line/40 border-y border-line/40" aria-label="Classes">
      {courses.map((course) => (
        <li key={course.id}>
          <Link to={`/classes/${course.id}`} className="group block py-4">
            <span className="block text-lg font-semibold underline-offset-4 group-hover:underline">{course.name}</span>
            <span className="text-ink-soft">
              {[course.code !== course.name && course.code, course.termName].filter(Boolean).join(', ')}
            </span>
          </Link>
        </li>
      ))}
    </ul>
  )
}
