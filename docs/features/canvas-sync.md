# Canvas sync

Canvas sync reads your classes from Canvas, as the source for [study guidance](study-guidance.md). The site doesn't show them again; it links to Canvas. A browser extension does the reading, because the school doesn't allow access tokens. [Why an extension](../decisions/0003-canvas-browser-extension.md).

## Setting it up

The home page guides you through this, and ticks off each step:

1. **Get the extension.** Download it from the page, unzip it, and load it in Chrome or Edge.
2. **Connect Canvas.** Open Canvas, click the extension, and choose "Use this Canvas".

**Not now** hides the steps. They stay available in Settings.

## When it runs, and for which classes

- **It starts by itself** when you open the home page, if the last time was over an hour ago. **Refresh** starts it at once. With several tabs open, only one starts it.
- **It reads the classes that are running now.** A class is running if its end date hasn't passed. Without an end date, it is running if it has something due from 30 days ago onwards.
- **Settings lists every class**, with a switch that overrides this. You never have to open it.

## What happens during a sync

```mermaid
sequenceDiagram
    participant Site as Website
    participant Ext as Extension
    participant Canvas
    participant API as Backend
    Site->>API: POST /api/canvas/syncs
    API-->>Site: Token, valid for one hour
    Site->>Ext: start-sync, with the token and classes
    loop Each class
        Ext->>Canvas: Read everything in the class
        Ext->>API: Upload the class
        API-->>Ext: Which files are new or changed
    end
    loop Each needed file
        Ext->>Canvas: Download
        Ext->>API: Upload
    end
    Ext->>API: Finished, with what was skipped
    Note over Site,API: The website asks for progress every 2 seconds
```

Classes go first because they are quick. Deadlines show up while the files are still arriving. When the sync ends, the model starts [reading what is new](study-guidance.md#reading).

**The website and the extension talk** by posting messages on the page. A small script from the extension, called the bridge, passes them on. It accepts messages only from our own page.

**The browser may stop the extension** when it looks idle. The extension saves what is left after every step, and an alarm restarts it every 30 seconds until the work is done. This list, including the token, is kept in memory and is gone when the browser closes.

## How files are found

Most classes hide their full list of files, and many hide their list of pages. The extension looks in three places:

1. The class's own lists, if they are allowed
2. The modules
3. Links in the syllabus, assignments, announcements and pages

It follows links from page to page until it finds nothing new. A file found twice is stored once. A file that isn't linked anywhere can't be found when the list is hidden.

## What is kept, changed and deleted

- **Syncing again updates** what is there. It doesn't create copies.
- **Files are downloaded again** only when Canvas has a newer version, or our copy is missing.
- **Something deleted in Canvas** is deleted here only if Canvas gave us the complete list it was in. With a hidden or partly read list, we can't tell "deleted" from "not shown", so old items stay. For files and pages, everything that could link to them must also have been read.
- **Something your teacher locks later** keeps the text and files that were saved before.
- **Switching a class off** stops reading it, and hides its suggestions. **Remove** also deletes it from the platform. It stays away until you switch it on again. Canvas is never changed.

## What is skipped

The home page lists everything that couldn't be imported, with the reason.

| Reason | Meaning |
|---|---|
| Locked in Canvas | The teacher hasn't opened it, or has closed it again |
| Larger than 100 MB | It can still be opened in Canvas |
| Canvas refused access | You aren't allowed to see it |
| Canvas could not find it | A link to something that was deleted |
| It could not be downloaded | The connection failed, or the file is on an unexpected site |
| This site could not save it | The backend was unavailable or had a problem |

For each assignment, the score, the hand-in date, and whether it is missing or excused are read too. What you handed in, comments, final grades and discussions aren't.

## Safety

- The extension sends Canvas only `GET` requests, which read and never change.
- It can read only the Canvas address you approve, Canvas's file storage, and our own site.
- Your Canvas password and cookies are never sent to the backend.
- The token works for [one sync, for one hour](../decisions/0004-sync-tokens.md).
- HTML from Canvas is cleaned before it is stored. Scripts are removed. Pictures and embedded videos become links, and equations become LaTeX text.
- Course files are used only by the backend. The website links to them in Canvas.

## If something goes wrong

| Problem | Try |
|---|---|
| Step 1 doesn't tick itself off | Reload the page. Check that the extension is turned on. |
| "Your classes couldn't be read" | Check that you chose the right site, by clicking the extension on your Canvas page. |
| "You're logged out of Canvas" | Log in to Canvas in the same browser, then press **Refresh**. |
| The extension is older than the site | Download it again, replace the folder, and press the reload arrow on the extensions page. |
| A sync stays at the same step | Choose **Start again**. The new sync replaces the old one. |

## Changing the extension

`npm run dev` and `npm run build` in `frontend/` build the extension first. The result goes in `extension/dist`, and a zip of it in `frontend/public`. While developing, load `extension/dist` directly, and press the reload arrow after each build.

Raise the version in `extension/package.json` when the site needs the new extension. The site then asks people with an older one to update.

The site's address is in three places: `extension/src/site.ts`, and twice in `extension/public/manifest.json`. All need to change if the site moves.

## Where the code is

| Job | File |
|---|---|
| Talking to Canvas: paging, retries, logins | `extension/src/canvas/client.ts` |
| Reading a class, finding files and pages | `extension/src/canvas/reader.ts`, `links.ts` |
| Running and resuming a sync | `extension/src/sync/runner.ts` |
| Messages between site and extension | `shared/extension-messages.ts`, `extension/src/relay.ts` |
| Setup steps, automatic refresh, progress | `frontend/src/canvas/` |
| Switches for classes | `frontend/src/settings/SettingsPage.tsx`, `backend/.../canvas/ClassChoices.java` |
| Syncs and tokens | `backend/.../canvas/CanvasSyncService.java`, `UploadSecurityConfig.java` |
| Saving a class, cleaning HTML | `backend/.../course/CourseImportService.java`, `HtmlCleaner.java` |
| Storing files | `backend/.../storage/LocalFileStorage.java` |
