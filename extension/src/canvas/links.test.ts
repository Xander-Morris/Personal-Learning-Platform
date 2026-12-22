import { expect, test } from 'vitest'
import { findLinks } from './links.ts'

test('finds files and pages of the same class', () => {
  const html = `
    <a href="https://canvas.example.edu/courses/1/files/10/download?wrap=1" data-api-endpoint="https://canvas.example.edu/api/v1/courses/1/files/10">A</a>
    <a href="/courses/1/files/11?verifier=x">B</a>
    <a href='/files/12/download'>C</a>
    <a href="/courses/1/files?preview=13">D</a>
    <a href="/courses/1/pages/week-1-notes#top">E</a>
    <a href="/courses/1/pages/caf%C3%A9">F</a>`

  expect(findLinks(html, '1')).toEqual({ fileIds: ['10', '11', '12', '13'], pageSlugs: ['week-1-notes', 'café'] })
})

test('ignores other classes, other sites and people’s own files', () => {
  const html = `
    <a href="/courses/12/files/10">A</a>
    <a href="/users/1/files/11">B</a>
    <a href="https://example.com/files/12">C</a>
    <a href="/courses/12/pages/notes">D</a>
    <a href="/courses/1/pages">E</a>
    <a href="/courses/1/pages/%E0%A4%A">F</a>`

  expect(findLinks(html, '1')).toEqual({ fileIds: [], pageSlugs: [] })
})
