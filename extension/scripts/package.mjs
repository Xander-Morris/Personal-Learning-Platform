// Finishes a build: adds the version to the manifest, then puts a zip where the website offers it for download.
import { mkdirSync, readdirSync, readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { zipSync } from 'fflate'

const extension = fileURLToPath(new URL('..', import.meta.url))
const dist = join(extension, 'dist')
const site = join(extension, '../frontend/public')

const { version } = JSON.parse(readFileSync(join(extension, 'package.json'), 'utf8'))
const manifest = join(dist, 'manifest.json')
writeFileSync(manifest, JSON.stringify({ ...JSON.parse(readFileSync(manifest, 'utf8')), version }, null, 2))

// The browser runs the bridge as a plain script, where an import would stop it from loading.
if (/^\s*(import|export)\b/m.test(readFileSync(join(dist, 'bridge.js'), 'utf8'))) {
  throw new Error('bridge.js must not import or export anything')
}

const files = readdirSync(dist, { recursive: true, withFileTypes: true }).filter((entry) => entry.isFile())
const contents = Object.fromEntries(
  files.map((file) => {
    const path = join(file.parentPath, file.name)
    // No folder inside the zip, because Windows already unzips into one with the zip's name.
    return [path.slice(dist.length + 1).replaceAll('\\', '/'), readFileSync(path)]
  }),
)
mkdirSync(site, { recursive: true })
writeFileSync(join(site, 'canvas-extension.zip'), zipSync(contents))
console.log(`Packaged version ${version} (${files.length} files)`)
