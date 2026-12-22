import { useQuery } from '@tanstack/react-query'
import { fetchDueSoon } from '../api/courses.ts'
import { formatDate } from '../format.ts'

export default function DueSoon() {
  // Its key starts with "courses", so it is refreshed together with the class list.
  const { data: assignments, error } = useQuery({ queryKey: ['courses', 'due-soon'], queryFn: fetchDueSoon })

  return (
    <section>
      <h2 className="text-xl font-semibold tracking-tight">Due soon</h2>
      {error && <p role="alert">{error.message}</p>}
      {assignments?.length === 0 && <p className="mt-3 text-ink-soft">Nothing is due in the next two weeks.</p>}
      <ul className="mt-3 grid gap-4">
        {assignments?.map((assignment) => (
          <li key={assignment.id}>
            <a href={assignment.url} target="_blank" rel="noreferrer" className="link">
              {assignment.name}
            </a>
            <span className="block text-sm text-ink-soft">
              {formatDate(assignment.dueAt)}, {assignment.courseCode}
            </span>
          </li>
        ))}
      </ul>
    </section>
  )
}
