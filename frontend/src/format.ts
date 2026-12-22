const date = new Intl.DateTimeFormat(undefined, { weekday: 'short', month: 'short', day: 'numeric' })
const time = new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit' })
const relative = new Intl.RelativeTimeFormat('en')


/** For example "today, 11:59 PM" or "Tue, Jan 5, 11:59 PM". */
export function formatDue(value: string) {
  const day = new Date(value)
  const isIn = (days: number) => {
    const other = new Date()
    other.setDate(other.getDate() + days)
    return other.toDateString() === day.toDateString()
  }
  return `${isIn(0) ? 'today' : isIn(1) ? 'tomorrow' : date.format(day)}, ${time.format(day)}`
}

/** For example "2 hours ago". */
export function timeAgo(value: string) {
  const minutes = Math.round((Date.now() - new Date(value).getTime()) / 60_000)
  if (minutes < 1) return 'just now'
  if (minutes < 60) return relative.format(-minutes, 'minute')
  if (minutes < 60 * 24) return relative.format(-Math.round(minutes / 60), 'hour')
  return relative.format(-Math.round(minutes / 60 / 24), 'day')
}

export const plural = (count: number, one: string, many = `${one}s`) => `${count} ${count === 1 ? one : many}`

/** Schools put a term and section around the code: "2026FallB-X-MAT343-70922" is "MAT 343". */
export function courseLabel(code: string) {
  const match = code.match(/\b([A-Z]{2,4}) ?(\d{3}[A-Z]?)\b/)
  return match ? `${match[1]} ${match[2]}` : code
}
