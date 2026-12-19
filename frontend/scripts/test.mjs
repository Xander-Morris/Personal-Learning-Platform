// On Windows, VS Code can open terminals in "c:\..." rather than "C:\...". Vitest then
// loads itself twice and finds no tests, so start it from the folder's true path.
import { spawnSync } from 'node:child_process'
import { realpathSync } from 'node:fs'
import { join } from 'node:path'

const cwd = realpathSync.native(process.cwd())
const vitest = join(cwd, 'node_modules', 'vitest', 'vitest.mjs')
const args = process.argv.slice(2)
const { status } = spawnSync(process.execPath, [vitest, ...(args.length ? args : ['run'])], {
  cwd,
  stdio: 'inherit',
})
process.exit(status ?? 1)
