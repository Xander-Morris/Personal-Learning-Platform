# Canvas Sync Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Bring your chosen Canvas classes, with their files, into the website through a bundled browser extension.

**Architecture:** The website starts a sync and passes a one-hour token to the extension. The extension reads Canvas with the browser's login and uploads each class, then its files, to the backend. The website shows progress and the imported classes.

**Tech Stack:** Existing Spring Boot, PostgreSQL, React, Vite and TanStack Query. New: jsoup, React Router, and a Manifest V3 extension in TypeScript with Vite and Vitest.

**Spec:** [Canvas sync design](2026-12-21-canvas-sync.md)

## Global Constraints

- The extension sends only `GET` requests to Canvas. Canvas cookies and passwords never go to the backend.
- Chrome and Edge only, minimum version 116.
- Sync tokens last 1 hour, belong to one sync, and are stored only as a SHA-256 hash.
- Files are at most 100 MB (104,857,600 bytes). Larger ones are listed as skipped.
- Every query for course data filters by the signed-in user's ID. Another account's data answers `404`.
- Canvas IDs are strings everywhere, because JavaScript can't hold every Canvas ID exactly. Send `Accept: application/json+canvas-string-ids, application/json`.
- A partial section never deletes anything.
- Each task updates the docs pages it affects, in plain language.
- Work on a branch named `canvas-sync`, with one commit per task. Nothing is pushed.

## Review Focus

1. Sync pressed twice, or in two tabs: the newer sync replaces the older one, whose token stops working. (Task 2)
2. A file linked from several places in one class: one record and one download. (Tasks 3, 5)
3. A file upload cut off halfway: the previous copy stays intact and the file is requested again. (Task 3)
4. An assignment without a due date: shown under "No due date", and never as due soon. (Tasks 4, 9)
5. Logged out of Canvas partway through: the sync stops with a clear message and keeps what arrived. (Task 6)

## File Structure

| Location | Responsibility |
|---|---|
| `backend/.../canvas/` | Connection, sync lifecycle, tokens, upload endpoints |
| `backend/.../course/` | Course entities, import rules, reading and removing courses |
| `backend/.../storage/` | `FileStorage` and its local-folder version |
| `extension/src/canvas/` | Everything that knows how Canvas works |
| `extension/src/sync/` | Running, saving and resuming a sync |
| `extension/src/background.ts`, `bridge.ts`, `popup.ts` | Browser entry points |
| `shared/extension-messages.ts` | Message types used by both the website and the extension |
| `frontend/src/canvas/` | Setup guide, class chooser, progress |
| `frontend/src/courses/` | Class list, due soon, class page |

`...` stands for `src/main/java/com/learningplatform`. Backend tests mirror these packages and follow `UserApiTests`: real HTTP layer, real test database, rolled back.

---

### Task 1: Database and file storage

**Files:** Create `V2__create_canvas_sync.sql`, `storage/FileStorage.java`, `storage/LocalFileStorage.java`, `LocalFileStorageTests.java`. Modify `application.properties`, `docs/reference/database.md`, `docs/reference/settings.md`.

**Produces:**

```java
public interface FileStorage {
    /** Stores the whole stream or nothing. Throws FileTooLargeException past maxBytes. */
    long save(String key, InputStream content, long maxBytes) throws IOException;
    Optional<Resource> open(String key);
    void deleteAll(String keyPrefix);
}
```

Tables. All IDs are UUIDs, all foreign keys use `ON DELETE CASCADE`, and all Canvas IDs are `VARCHAR(64)`:

| Table | Columns besides `id` | Unique |
|---|---|---|
| `canvas_connections` | `user_id`, `origin`, `created_at` | `user_id` |
| `canvas_syncs` | `user_id`, `canvas_origin`, `status`, `token_hash`, `expires_at`, `course_ids` JSONB, `courses_done`, `files_total`, `files_done`, `current_step`, `skipped` JSONB, `started_at`, `finished_at` | `token_hash` |
| `courses` | `user_id`, `canvas_origin`, `canvas_id`, `name`, `code`, `term_name`, `canvas_url`, `syllabus_html`, `synced_at` | `user_id, canvas_origin, canvas_id` |
| `course_modules` | `course_id`, `canvas_id`, `name`, `position` | `course_id, canvas_id` |
| `module_items` | `module_id`, `canvas_id`, `title`, `type`, `content_id`, `url`, `position`, `indent` | `module_id, canvas_id` |
| `assignments` | `course_id`, `canvas_id`, `name`, `description_html`, `due_at` nullable, `points` nullable, `url` | `course_id, canvas_id` |
| `pages` | `course_id`, `canvas_id`, `title`, `body_html`, `url`, `updated_at` | `course_id, canvas_id` |
| `announcements` | `course_id`, `canvas_id`, `title`, `body_html`, `posted_at`, `url` | `course_id, canvas_id` |
| `course_files` | `course_id`, `canvas_id`, `name`, `content_type`, `size`, `canvas_updated_at`, `storage_key` nullable, `stored_updated_at` nullable, `url` | `course_id, canvas_id` |

- [ ] Write failing storage tests: `savesAndOpens`, `failedStreamKeepsPreviousCopy`, `refusesMoreThanTheLimitAndLeavesNothingBehind`, `deletesOnlyThePrefix`, `refusesKeysOutsideTheFolder` (key `../x` throws `IllegalArgumentException`).
- [ ] Run `.\mvnw.cmd test -Dtest=LocalFileStorageTests`. Expect a compile failure.
- [ ] Implement. Write to a temporary file in the same folder, then move it into place. The folder is `app.storage.folder`, by default `${user.home}/.learning-platform/files` so it doesn't depend on where the backend starts.
- [ ] Add the migration. Run `.\mvnw.cmd test`. Expect all tests to pass, which also proves the migration runs.
- [ ] Update the docs and commit: `feat: add canvas sync tables and file storage`.

### Task 2: Sync lifecycle and tokens

**Files:** Create in `canvas/`: `CanvasConnection`, `CanvasSync`, their repositories, `CanvasSyncService`, `CanvasController`, `SyncTokenFilter`, `UploadController`, DTOs, `CanvasSyncApiTests`. Modify `SecurityConfig.java`, `docs/reference/api.md`.

**Produces:**

| Request | Body | Response |
|---|---|---|
| `GET /api/canvas` | | `{origin, latestSync}`, each may be null |
| `POST /api/canvas/syncs` | `{canvasOrigin, courseIds}` | `201 {id, token, expiresAt}` |
| `GET /api/canvas/syncs/{id}` | | `SyncResponse` |
| `PUT /api/canvas/uploads/progress` | `{currentStep, filesTotal, filesDone}` | `204` |
| `POST /api/canvas/uploads/finish` | `{outcome, skipped}` | `204` |

`SyncResponse` is `{id, status, coursesTotal, coursesDone, filesTotal, filesDone, currentStep, skipped: [{courseName, part, reason}], startedAt, finishedAt}`. `status` is `RUNNING`, `DONE`, `LOGGED_OUT`, `FAILED`, `REPLACED` or `EXPIRED`; `outcome` is one of the first four except `RUNNING`. A running sync past its expiry reads as `EXPIRED`.

The upload paths get their own security filter chain, before the existing one: `/api/canvas/uploads/**`, stateless, CSRF off, `Authorization: Bearer <token>`. `SyncTokenFilter` makes the sync's ID the principal name. A valid login session alone is not accepted there.

- [ ] Write failing tests: `startsSyncAndStoresOnlyTheTokenHash`, `startingAgainReplacesTheRunningSync` (the old token gets `401`, its status is `REPLACED`), `expiredTokenIsRefused`, `finishedTokenIsRefused`, `sessionCannotUseUploadPaths`, `tokenCannotUseOtherPaths` (`GET /api/users/me` gives `401`), `cannotReadAnotherAccountsSync` (`404`), `rejectsNonHttpsOrigin`, `rejectsEmptyCourseList`.
- [ ] Run `.\mvnw.cmd test -Dtest=CanvasSyncApiTests`. Expect failure.
- [ ] Implement. Tokens are 32 random bytes from `SecureRandom`, base64url encoded. `canvasOrigin` must be `https`, with no path.
- [ ] Run all backend tests. Expect them to pass. Update the docs and commit: `feat: add canvas sync sessions`.

### Task 3: Importing classes and files

**Files:** Create in `course/`: entities and repositories for Task 1's course tables, `CourseImportService`, `HtmlCleaner`, `CourseImportApiTests`, `HtmlCleanerTests`. Modify `UploadController`, `UserService` (publish `UserDeletedEvent(UUID userId)`), `pom.xml` (jsoup).

**Consumes:** `FileStorage`; the sync ID principal.

**Produces:**

- `PUT /api/canvas/uploads/courses/{canvasId}` with a `CourseUpload` body returns `{filesNeeded: string[]}`.
- `PUT /api/canvas/uploads/files/{canvasCourseId}/{canvasFileId}` with the raw file as its body returns `204`, or `413` above the limit.

```ts
interface Section<T> { complete: boolean; items: T[] }
interface CourseUpload {
  name: string; code: string; termName: string | null; canvasUrl: string; syllabusHtml: string | null
  modules: Section<{ canvasId: string; name: string; position: number; items: ModuleItem[] }>
  assignments: Section<{ canvasId: string; name: string; descriptionHtml: string | null; dueAt: string | null; points: number | null; url: string }>
  pages: Section<{ canvasId: string; title: string; bodyHtml: string | null; url: string; updatedAt: string | null }>
  announcements: Section<{ canvasId: string; title: string; bodyHtml: string | null; postedAt: string | null; url: string }>
  files: Section<{ canvasId: string; name: string; contentType: string | null; size: number; updatedAt: string | null; url: string }>
}
interface ModuleItem { canvasId: string; title: string; type: string; contentId: string | null; url: string | null; position: number; indent: number }
```

- [ ] Write failing import tests: `importsACourse`, `repeatingAnUploadCreatesNoCopies`, `completeSectionRemovesMissingItems`, `incompleteSectionRemovesNothing`, `sameFileTwiceIsStoredOnce`, `asksOnlyForNewOrChangedFiles`, `interruptedFileIsAskedForAgain`, `refusesCourseOutsideTheSync` (`403`), `sameCanvasCourseInTwoAccountsStaysSeparate`, `deletingTheAccountDeletesStoredFiles`.
- [ ] Write failing cleaner tests: a `<script>`, an `onclick` and a `javascript:` link are removed; `/courses/1/files/2` becomes a full Canvas address; `<img src="/x.png" alt="Graph">` becomes `<a href="https://canvas.example.edu/x.png">Image: Graph</a>`.
- [ ] Run both test classes. Expect failure.
- [ ] Implement. One course is one transaction. The storage key is `{userId}/{courseId}/{courseFileId}`, never the Canvas file name. Delete stored files only after the database transaction commits.
- [ ] Run all backend tests. Expect them to pass. Commit: `feat: import canvas courses and files`.

### Task 4: Reading classes

**Files:** Create `course/CourseController`, `CourseService`, DTOs, `CourseApiTests`. Modify `docs/reference/api.md`.

**Produces:**

| Request | Response |
|---|---|
| `GET /api/courses` | `[{id, canvasId, name, code, termName, canvasUrl, syncedAt}]`, ordered by code |
| `GET /api/courses/due-soon` | `[{id, courseId, courseCode, name, dueAt, url}]`, the next 14 days, soonest first |
| `GET /api/courses/{id}` | The course with `syllabusHtml`, `modules`, `assignments`, `pages`, `announcements`, `files`; each file has `stored: boolean` |
| `GET /api/courses/{id}/files/{fileId}` | The file, as an attachment |
| `DELETE /api/courses/{id}` | `204` |

- [ ] Write failing tests: `listsOnlyMyCourses`, `dueSoonLeavesOutPastLaterAndUndated`, `returnsModulesInOrder`, `downloadsWithTheOriginalName` (including the name `Übung 1.pdf`), `missingStoredFileIsNotFound`, `everyPathHidesOtherAccountsCourses` (`404` for read, download and delete), `removingACourseDeletesItsFiles`.
- [ ] Run `.\mvnw.cmd test -Dtest=CourseApiTests`. Expect failure.
- [ ] Implement, then run all backend tests. Expect them to pass. Update the docs and commit: `feat: add course endpoints`.

### Task 5: Reading Canvas in the extension

**Files:** Create `extension/` with `package.json`, `tsconfig.json`, `vite.config.ts`, `src/canvas/client.ts`, `links.ts`, `reader.ts`, a fake Canvas in `src/test/fakeCanvas.ts`, and tests beside each file.

**Produces:**

```ts
// client.ts
class CanvasError extends Error { reason: 'logged-out' | 'refused' | 'not-found' | 'unreachable' | 'unexpected' }
class CanvasClient {
  constructor(origin: string, wait?: (ms: number) => Promise<void>)
  get<T>(path: string): Promise<T>
  list<T>(path: string): Promise<Section<T>>   // complete is false if a later page fails
  download(url: string): Promise<Blob>
}
// links.ts
function findLinks(html: string, courseId: string): { fileIds: string[]; pageSlugs: string[] }
// reader.ts
interface CourseChoice { canvasId: string; name: string; code: string; termName: string | null; suggested: boolean }
function listCourses(client: CanvasClient, now: Date): Promise<CourseChoice[]>
function readCourse(client: CanvasClient, canvasId: string): Promise<{ upload: CourseUpload; downloads: Record<string, string>; skipped: { part: string; reason: string }[] }>
```

- [ ] Write failing client tests: accepts JSON with and without `while(1);`; reads three pages through `Link`; refuses a next link on another origin; `401` and an HTML login page both give `logged-out`; "Rate Limit Exceeded" with `403`, or `429`, is retried after 5, 10 and 20 seconds and then gives `refused`; never sends anything but `GET`; at most 4 requests run at once.
- [ ] Write failing reader tests:
  - `listCourses`: suggested when `course.end_at ?? term.end_at` is in the future; not suggested when it is past or missing.
  - `readCourse` with refused Files (`403`) and Pages (`404`) lists still returns files and pages found through modules, the syllabus, assignments, announcements and other pages. Both sections have `complete: false`.
  - A file found in a module and in an assignment appears once.
  - A locked file, or one over 100 MB, is in `skipped` and not in `downloads`.
  - A refused list isn't reported in `skipped` by itself, because it is normal at this school. Individual items that fail to open are.
  - `logged-out` is thrown rather than listed as skipped.
- [ ] Run `npm test` in `extension/`. Expect failure, implement, and run again. Expect a pass.
- [ ] Commit: `feat: read canvas courses in the extension`.

### Task 6: Running a sync

**Files:** Create `shared/extension-messages.ts`; `extension/src/sync/runner.ts`, `uploader.ts`; `src/background.ts`, `bridge.ts`, `popup.html`, `popup.ts`; `public/manifest.json`; `scripts/package.mjs`; tests for the runner and bridge.

**Produces:**

```ts
type ToExtension =
  | { type: 'hello' }
  | { type: 'list-courses' }
  | { type: 'start-sync'; token: string; courseIds: string[] }
type FromExtension =
  | { type: 'hello'; version: string; canvasOrigin: string | null }
  | { type: 'courses'; courses: CourseChoice[] }
  | { type: 'started' }
  | { type: 'error'; reason: 'logged-out' | 'no-canvas' | 'no-permission' | 'unreachable' }
// On window.postMessage, each is wrapped as
// { source: 'learning-platform-site' | 'learning-platform-extension', id: string, message }
```

- Manifest: `host_permissions` is `http://localhost:5173/*`. `optional_host_permissions` is `https://*/*`. `permissions` are `activeTab`, `storage` and `alarms`. The bridge runs only on `http://localhost:5173/*`.
- The bridge accepts a message only when `event.source === window`, its origin is the page's own, and its `source` is `learning-platform-site`.
- The bridge must build to one file without imports, because content scripts can't be modules. It may import types only.
- "Use this Canvas" in the popup asks for access to that origin and `https://*.inscloudgate.net/*`, then stores the origin in `chrome.storage.local`.
- Sync state, including the token, is in `chrome.storage.session`, which is cleared when the browser closes. A 30-second alarm restarts an unfinished sync.
- Uploads go to `http://localhost:5173/api/canvas/uploads/...` with `credentials: 'omit'`.
- `npm run build` creates `extension/dist` and `frontend/public/canvas-extension.zip` (git-ignored). The manifest version comes from `extension/package.json`.

- [ ] Write failing runner tests: uploads each course, then only the files in `filesNeeded`; a restart continues with the remaining work and doesn't repeat finished courses; one failed file is skipped and the rest continue; `logged-out` finishes with `LOGGED_OUT`; an upload answered with `401` stops the sync quietly.
- [ ] Write failing bridge tests: ignores another origin, another window and an unknown `source`.
- [ ] Run, implement, and run again. Expect a pass, and `npm run build` to create both outputs.
- [ ] **Checkpoint with the user on the real Canvas.** Load `extension/dist`, sync one class that hides its Files list, and compare the result with Canvas. If linked files or pages don't open, stop and discuss it before Task 7.
- [ ] Commit: `feat: sync canvas through the extension`.

### Task 7: Setup guide

**Files:** Create `frontend/src/api/canvas.ts`, `frontend/src/canvas/extension.ts`, `useExtension.ts`, `SetupGuide.tsx`, `SetupGuide.test.tsx`. Modify `App.tsx` (React Router), `HomePage.tsx`, `package.json`, `.gitignore`, `README.md`.

**Consumes:** `shared/extension-messages.ts`; `GET /api/canvas`.

**Produces:** `useExtension(): { status: 'checking' | 'missing' | 'outdated' | 'ready'; canvasOrigin: string | null; listCourses(): Promise<CourseChoice[]>; startSync(token: string, courseIds: string[]): Promise<void> }`

- An extension that doesn't answer `hello` within 1 second is `missing`. It is checked again whenever the page regains focus, so steps tick off by themselves.
- It is `outdated` when its version is lower than the one in `extension/package.json`.
- `predev` and `prebuild` build the extension, so the download always matches the site.
- When classes are already imported and the extension is missing, the classes still show, with "Reinstall the extension to sync again."

- [ ] Write failing tests: each of the three steps in its waiting and done states; the outdated prompt; the unsupported message on Firefox and on a phone; imported classes still showing without the extension.
- [ ] Run `npm test`, implement, and run again. Expect a pass, including the existing 7 tests.
- [ ] Update the README's setup commands and commit: `feat: guide users through installing the extension`.

### Task 8: Choosing classes and watching a sync

**Files:** Create `frontend/src/canvas/ClassChooser.tsx`, `SyncStatus.tsx`, and tests.

**Consumes:** `useExtension`, the Task 2 endpoints, and `GET /api/courses`.

- First sync: suggested classes are ticked. Later: the classes already imported are ticked, plus newly suggested ones.
- "Sync now" uses the classes already imported. "Change classes" opens the chooser.
- Progress is fetched every 2 seconds while the status is `RUNNING`. When it ends, the course queries refresh.
- Messages: `LOGGED_OUT` "You're logged out of Canvas. Log in there, then sync again." `EXPIRED` "The sync took too long and stopped. Sync again to get the rest." `REPLACED` "A newer sync took over." `FAILED` "The sync stopped because of a problem. What arrived was kept."

- [ ] Write failing tests: ticked defaults for first and later syncs; the button reads `Sync 2 classes` and is disabled at zero; progress updates; skipped parts are listed by class; each ending shows its message.
- [ ] Run, implement, and run again. Expect a pass. Commit: `feat: choose classes and follow a sync`.

### Task 9: Home and class pages

**Files:** Create `frontend/src/api/courses.ts`, `frontend/src/courses/CourseList.tsx`, `DueSoon.tsx`, `CoursePage.tsx`, and tests. Modify `HomePage.tsx`, `App.tsx`.

- Routes: `/` and `/classes/:courseId/:section?`, with `modules` as the default section.
- Sections: Modules, Assignments, Announcements, Files, Pages, Syllabus. An empty section says "Nothing was imported here" and links to Canvas.
- Dates use the browser's time zone. Assignments are sorted by due date, with "No due date" last.
- "Remove class" asks for confirmation and explains that Canvas isn't affected.

- [ ] Write failing tests: due soon and class list; each section; undated assignments; empty section; unknown class shows "Class not found"; reloading on a class address keeps you there; removing a class.
- [ ] Run, implement, and run again. Expect a pass, plus clean `npm run lint` and `npm run build`. Commit: `feat: add class pages`.

### Task 10: Full check and docs

**Files:** Create `docs/features/canvas-sync.md`. Modify `docs/README.md`, `docs/architecture.md`, `docs/decisions/` 3 to 5, and the design's status. Delete `spikes/canvas-probe/`.

- [ ] Run all three test suites, lint and builds. Expect everything to pass.
- [ ] With the user, sync all chosen classes on the real Canvas. Check that a second sync downloads nothing unchanged, that logging out of Canvas mid-sync shows the right message, and that nothing in Canvas changed.
- [ ] Write the feature page: setup, how a sync works, how files are found, what is skipped, limits, common problems, and where the code is.
- [ ] Mark decisions 3 to 5 as in use, and check every link in `docs/`.
- [ ] Commit: `docs: document canvas sync`.
