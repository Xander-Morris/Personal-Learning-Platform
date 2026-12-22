/** The download and how to install it. The zip is built from extension/ together with this site. */
export default function DownloadExtension() {
  return (
    <>
      <a href="/canvas-extension.zip" download className="button inline-block">
        Download extension
      </a>
      <ol className="mt-4 list-decimal space-y-1 pl-5 text-ink-soft">
        <li>Unzip the download and keep the folder somewhere permanent.</li>
        <li>
          Open <code>chrome://extensions</code>, or <code>edge://extensions</code> in Edge.
        </li>
        <li>Turn on “Developer mode”.</li>
        <li>Choose “Load unpacked” and pick the unzipped folder, the one with <code>manifest.json</code> in it.</li>
        <li>Come back to this page.</li>
      </ol>
    </>
  )
}
