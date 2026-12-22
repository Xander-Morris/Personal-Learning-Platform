# Design: Canvas sync

**Status:** approved and built on 2026-12-21. Kept as history: [Canvas sync](../features/canvas-sync.md) describes how it works now. See also the [build plan](2026-12-21-canvas-sync-plan.md).

## Why

The platform should help you study from everything your classes give you, without you collecting it by hand first. Your classes are in Canvas, so Canvas should fill the platform.

Your school doesn't let students create Canvas access tokens. The website therefore can't fetch your classes itself. Your browser can, because you are already logged in there. A browser extension does the reading and hands the results to the website.

## What the test showed

A small test extension was run against the real Canvas on 2026-12-21.

| Finding | What it changes |
|---|---|
| Login, reading classes and downloading a file all work | The approach stands |
| Canvas calls 27 classes "active" | You choose which classes to sync. Current ones are ticked for you. |
| The Files list is refused in 26 of 27 classes, and the Pages list in 24 | Files and pages are also found through modules and through links in assignments, announcements and the syllabus |
| One class has 395 announcements | Long lists must be read to the end |

The test did not show whether every linked file and page opens in a class that hides its lists. The plan checks this on the real Canvas before the website is built.

## Goals

- Install one extension, choose your classes, press **Sync**, and see them on the site.
- Make it obvious that the extension is needed, and guide you through installing it.
- Keep the website and the extension in one project, built and documented together.
- Download course files, so later features can read them.
- Provide organized documentation that explains how the system works and why.

## Not in this project

- Uploading files by hand, searching, AI features, concept maps and practice questions. They come later and build on this.
- Grades and submissions.
- Syncing while the browser is closed. Without a token this isn't possible.
- Firefox, Safari and the Chrome Web Store. The first version supports Chrome and Edge.

## What must never happen

- The extension changes something in Canvas. It only sends read (`GET`) requests.
- Your Canvas password or login cookies reach our server.
- One account sees another account's course materials.
- A failed or partial sync deletes materials that were imported earlier.

## Approaches considered

| Approach | Trade-off | Result |
|---|---|---|
| **Browser extension** | Gets everything your login can open. You have to start each sync, and there is one more piece to maintain. | **Chosen** |
| Canvas calendar link | Easy and automatic, but contains mostly due dates and no study material. | Possible later addition |
| Download, then upload by hand | Simple, but it is the work this project is meant to remove. | Rejected as the main route |
| Canvas access token | The simplest to build, but the school doesn't allow it. | Not possible |

## What you will see

**Before the extension is installed**, the home page is a setup guide:

```
Bring in your classes from Canvas

  1  Get the extension           [ Download extension ]
     Unzip it. Open chrome://extensions, turn on Developer mode,
     choose "Load unpacked", and pick the folder.
  2  Connect Canvas              waiting for step 1
     Open Canvas, click the extension, choose "Use this Canvas".
  3  Choose classes and sync     waiting for step 2
```

Each step ticks itself off when it is done. On an unsupported browser or a phone, the page says so instead of showing steps that can't work.

**Choosing classes** shows everything Canvas lists. Classes whose end date hasn't passed are ticked. Those that have ended, or have no dates, start unticked:

```
Choose classes to sync

  [x] CSE 101  Intro to Programming    Spring 2027
  [x] MAT 265  Calculus I              Spring 2027
  [ ] ENG 102  First-Year Composition  Fall 2025
                                       [ Sync 2 classes ]
```

You can change the choice later. Unticking a class keeps what was already imported; removing it is a separate button.

**After the first sync**, the home page shows your classes and what is due soon:

```
Your classes                       Synced 2 hours ago  [ Sync now ]

  CSE 101  Intro to Programming     Due soon
  MAT 265  Calculus I                 Homework 4    MAT 265   Tue
  PHY 121  Physics I                  Lab report    PHY 121   Fri
```

**A class page** has Modules, Assignments, Announcements, Files, Pages and Syllabus. Each item links back to Canvas.

**During a sync**, the page shows the class being read and the number of files left. If Canvas refuses part of a class, everything else still imports and the page lists what was skipped. If you are logged out of Canvas, it asks you to log in and try again.

If the extension is removed later, your imported classes stay. The Sync button is replaced by a prompt to reinstall it.

## How it works

```mermaid
sequenceDiagram
    participant Site as Website
    participant Ext as Extension
    participant Canvas
    participant API as Backend
    Site->>API: Start a sync
    API-->>Site: Short-lived sync token
    Site->>Ext: Sync, using this token
    Ext->>Canvas: Read classes (your existing login)
    Canvas-->>Ext: Classes, modules, assignments, files
    Ext->>API: Upload each class, then its files
    Site->>API: How far along is it?
    Ext->>API: Finished, with a list of skipped parts
```

### Extension

- It lives in `extension/` and uses TypeScript and Vite, like the website.
- Building it also places a zip where the website can offer it for download, so both always come from the same version of the code.
- A small script on our site tells the page that the extension is installed, and which version. The site prompts for an update when the version is too old.
- It asks for access to one Canvas address, the one you choose, rather than every website. It also needs access to `*.inscloudgate.net`, where Canvas stores files.
- It accepts Canvas's JSON with or without the `while(1);` prefix, which Canvas can add for logged-in browsers.
- It finds files and pages in three places: the class's own lists, its modules, and links inside its text. The same file found twice is stored once.
- It follows Canvas's `Link` headers to read every page of a long list.
- It makes a few requests at a time, and slows down when Canvas asks it to.
- Chrome can stop an extension's background script when it is idle. The extension saves its progress so an interrupted sync can continue.

### Backend

- Starting a sync returns a random token that expires after one hour. It can only upload to that one sync. Only a hash of it is stored.
- Upload endpoints accept this token instead of the normal login session, so the extension never holds your platform login.
- Each class is saved in one database transaction. Repeating an upload updates the same records rather than creating copies.
- An item that disappeared from Canvas is removed only when its whole section was read successfully. Where a class hides its Files or Pages list, old files and pages stay, because there is no complete list to compare with.
- HTML written in Canvas is cleaned with jsoup before it is stored, so it can't run scripts on our site. Pictures inside it become links, because they need a Canvas login to load.
- Files are sent only when they are new or changed. The limit is 100 MB per file, and larger ones are listed as skipped.
- Files are stored in a local folder outside the project, behind a small storage interface. Cloud object storage can replace it later without changing the rest of the code.

### Database

| Table | Holds |
|---|---|
| `canvas_connections` | The Canvas address used by an account |
| `canvas_syncs` | Each sync: status, progress, token hash, skipped parts |
| `courses` | Classes, including the syllabus |
| `course_modules`, `module_items` | The structure of a class, in order |
| `assignments`, `pages`, `announcements` | Course content |
| `course_files` | File details and where the stored copy is |

Every course belongs to one account, and everything else belongs to a course. Deleting an account also deletes its materials and stored files.

### Website

React Router is added, because a class page needs its own address. Existing colours, type and components stay.

## Documentation

```
docs/
  README.md         start here, with a reading order
  architecture.md   the parts and how they fit together, with diagrams
  features/         accounts.md, canvas-sync.md
  reference/        database.md, api.md, settings.md
  decisions/        one short page per major choice
  designs/          proposals like this one, kept as history
```

Each decision page answers four questions: what the problem was, what the options were, what was chosen and why, and what it costs.

The first decision pages are:

1. Login sessions in cookies, rather than JWTs
2. Database changes managed by Flyway, with Hibernate only checking
3. A browser extension for Canvas
4. A single-use token for each sync
5. Files outside the database, behind a storage interface

Reasons for the first two aren't recorded anywhere. Those pages will describe the trade-offs visible in the code and will not invent a history. `docs/backend.md` moves into the architecture page, marked as planned.

## Order of work

1. **Prove that Canvas can be read.** Build the smallest extension that lists your classes and downloads one file, and try it on your Canvas. If your school blocks this, stop and rethink before building the rest.
2. Docs structure, with pages for what already exists.
3. Database, sync endpoints and file storage.
4. The full extension.
5. Setup guide, home page and class pages.
6. Finish the Canvas docs and test a real sync from start to finish.

## Testing

- Backend tests run against the real test database. They cover account separation, expired tokens, repeated syncs, and partial syncs that must not delete anything.
- Extension tests use a fake Canvas. They cover long lists, refused sections, being logged out, and continuing after an interruption.
- Website tests cover each setup step, progress, skipped parts and an outdated extension.

## Risks

- **School rules.** Turning off tokens may reflect a wider policy on automated access. Check it before regular use.
- **Canvas changes.** Reading Canvas through a browser login is less official than using a token, so an update could break it. All Canvas-specific code stays in the extension to keep a fix small.
- **Installation friction.** "Load unpacked" is clumsy. Publishing to the Chrome Web Store would fix that if other people start using the site.
