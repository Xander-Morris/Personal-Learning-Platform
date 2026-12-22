import type { ReactNode } from 'react'
import ClassChooser from './ClassChooser.tsx'
import DownloadExtension from './DownloadExtension.tsx'
import { canRunExtension } from './extension.ts'
import type { Extension } from './useExtension.ts'

/** Shown until the first classes arrive. Each step opens when the one before it is done. */
export default function SetupGuide({ extension, lastChoice, onStarted }: {
  extension: Extension
  lastChoice: string[] | null
  onStarted: () => void
}) {
  const { status, canvasOrigin } = extension
  if (status === 'checking') return null
  const isInstalled = status === 'ready'

  return (
    <section className="mt-10 max-w-2xl">
      <h2 className="text-2xl font-semibold tracking-tight">Bring in your classes from Canvas</h2>
      <p className="mt-3 text-ink-soft">
        A small browser extension reads your classes with the Canvas login you already have. It never changes
        anything in Canvas, and your Canvas password stays in your browser.
      </p>
      <ol className="mt-8 grid gap-8">
        <Step number={1} title="Get the extension" isDone={isInstalled}>
          {status === 'outdated' && (
            <p className="mb-4">
              Your extension is older than this site. Download it again, replace the folder, and press the reload
              arrow on the extensions page.
            </p>
          )}
          {status === 'missing' && !canRunExtension() ? (
            <p>
              The extension doesn’t work in this browser. Open this site in Chrome or Edge on a computer. Your
              classes will then show up here too.
            </p>
          ) : (
            <DownloadExtension />
          )}
        </Step>
        <Step number={2} title="Connect Canvas" isDone={isInstalled && !!canvasOrigin} waitsFor={isInstalled ? undefined : 1}>
          <p>
            Open your school’s Canvas and log in. Click the extension in the toolbar, where it may be behind the
            puzzle piece, and choose “Use this Canvas”. Then come back here.
          </p>
        </Step>
        <Step number={3} title="Choose classes and sync" waitsFor={isInstalled && canvasOrigin ? undefined : 2}>
          <ClassChooser canvasOrigin={canvasOrigin!} lastChoice={lastChoice} onDone={onStarted} />
        </Step>
      </ol>
    </section>
  )
}

function Step({ number, title, isDone = false, waitsFor, children }: {
  number: number
  title: string
  isDone?: boolean
  waitsFor?: number
  children: ReactNode
}) {
  const isOpen = !isDone && !waitsFor
  return (
    <li className="grid grid-cols-[2rem_1fr] gap-x-4" aria-current={isOpen ? 'step' : undefined}>
      <span
        aria-hidden="true"
        className={`grid size-8 place-items-center rounded font-semibold ${isOpen ? 'bg-marker' : 'border border-line text-ink-soft'}`}
      >
        {isDone ? '✓' : number}
      </span>
      <div>
        <h3 className="text-lg/8 font-semibold">{title}</h3>
        {isDone && <p className="text-ink-soft">Done</p>}
        {waitsFor && !isDone && <p className="text-ink-soft">Waiting for step {waitsFor}</p>}
        {isOpen && <div className="mt-3">{children}</div>}
      </div>
    </li>
  )
}
