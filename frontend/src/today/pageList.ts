const MAX_RANGES = 3

/** For example "slides 12–14, 20". Null for files and pages where Canvas shows no page numbers. */
export function pageList(title: string, pages: number[]) {
  const word = { pdf: 'page', pptx: 'slide' }[title.split('.').at(-1)!.toLowerCase()]
  if (!word || pages.length === 0) return null

  const ranges: [number, number][] = []
  for (const page of pages) {
    const last = ranges.at(-1)
    if (last && page === last[1] + 1) last[1] = page
    else ranges.push([page, page])
  }
  const shown = ranges.slice(0, MAX_RANGES).map(([first, last]) => (first === last ? first : `${first}–${last}`)).join(', ')
  return `${word}${pages.length === 1 ? '' : 's'} ${shown}${ranges.length > MAX_RANGES ? ' and more' : ''}`
}
