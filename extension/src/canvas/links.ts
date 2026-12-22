/**
 * Finds the files and pages of one class that a piece of Canvas HTML links to.
 * Uses patterns because an extension's background script has no HTML parser.
 */
export function findLinks(html: string, courseId: string): { fileIds: string[]; pageSlugs: string[] } {
  const course = `/courses/${courseId}`
  return {
    fileIds: matches(html, [
      `${course}/files/(\\d+)`,
      `${course}/files/?\\?(?:[^"'\\s]*&(?:amp;)?)?preview=(\\d+)`,
      // Canvas also writes short links without the class.
      `["']/files/(\\d+)`,
    ]),
    pageSlugs: matches(html, [`${course}/pages/([^"'?#/\\s<>]+)`]).flatMap(decode),
  }
}

function matches(html: string, patterns: string[]) {
  const found = patterns.flatMap((pattern) =>
    [...html.matchAll(new RegExp(pattern, 'g'))].map((match) => ({ value: match[1], index: match.index })),
  )
  return [...new Set(found.sort((a, b) => a.index - b.index).map(({ value }) => value))]
}

function decode(slug: string) {
  try {
    return [decodeURIComponent(slug)]
  } catch {
    return []
  }
}
