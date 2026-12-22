# API

The backend runs on `http://localhost:8080`. During development, the website reaches it through `http://localhost:5173/api`.

| Request | Body | Success | Login needed |
|---|---|---|---|
| `POST /api/users` | JSON: `email`, `password`, `firstName`, `lastName` | `201` and the user | No |
| `POST /api/auth/login` | Form: `email`, `password` | `204` and a session cookie | No |
| `POST /api/auth/logout` | None | `204` | No |
| `GET /api/users/me` | None | `200` and the user | Yes |
| `PATCH /api/users/me` | JSON: `firstName`, `lastName`, either or both | `200` and the user | Yes |
| `PUT /api/users/me/password` | JSON: `currentPassword`, `newPassword` | `204` | Yes |
| `DELETE /api/users/me` | JSON: `password` | `204`, and you are logged out | Yes |

A user looks like this:

```json
{ "id": "7d0c...", "email": "ada@example.com", "firstName": "Ada", "lastName": "Lovelace" }
```

Except for uploads from the extension, every request that isn't a `GET` also needs the `X-XSRF-TOKEN` header, [explained here](../features/accounts.md#protection-against-forged-requests).

## Classes

All of these need a login, and only reach your own classes.

| Request | Success |
|---|---|
| `GET /api/courses` | `200`: your classes, without their contents. `current` says whether one gives suggestions now |
| `DELETE /api/courses/{id}` | `204`: the class and its files are gone from this site, but not from Canvas |

## Study guidance

All of these need a login, and only reach your own data. [What it means](../features/study-guidance.md).

| Request | Body | Success |
|---|---|---|
| `GET /api/today` | None | `200`: `updatedAt`, `hasCurrentClasses`, `doNext`, `learn`, `review` |
| `POST /api/today/dismissals` | JSON: `assignmentId` or `topicId` | `201`: `id`, which undoes it |
| `DELETE /api/today/dismissals/{id}` | None | `204` |
| `GET /api/topics/{id}` | None | `200`: name, summary, explanation, sources, upcoming work and tips |
| `POST /api/topics/{id}/explanation` | None | `200`: `explanation`, written first if it is missing or outdated |
| `GET /api/tips` | None | `200`: your tips, newest first |
| `POST /api/tips` | JSON: `text`, and `topicId` if it is about one topic | `201`: `id` |
| `PATCH /api/tips/{id}` | JSON: `text`, `sorted`, either or both | `204` |
| `DELETE /api/tips/{id}` | None | `204` |
| `GET /api/reading` | None | `200`: `left`, `failed`, `skipped`, `paused`, `offline` |
| `PUT /api/reading/paused` | JSON: `paused` | `204`. With `false`, reading also tries again if Ollama was off. |

A tip with `matched: false` is still waiting for the model. With `matched: true` and no `topics`, the model found none.

## Canvas sync, from the website

All of these need a login.

| Request | Body | Success |
|---|---|---|
| `GET /api/canvas` | None | `200`: `origin` and `latestSync`, both `null` before the first sync, plus `choices` and `cardHidden` |
| `PUT /api/canvas/choices/{canvasId}` | JSON: `canvasOrigin`, `included` | `204`: the class is switched on or off |
| `PUT /api/canvas/card` | JSON: `hidden` | `204`: the setup steps are hidden on the home page |
| `POST /api/canvas/syncs` | JSON: `canvasOrigin`, `courseIds` | `201`: `id`, `token`, `expiresAt` |
| `GET /api/canvas/syncs/{id}` | None | `200`: the sync |

`canvasOrigin` looks like `https://canvas.example.edu`. Starting a sync replaces one that is still running.

A sync has `id`, `status`, `courseIds`, `coursesTotal`, `coursesDone`, `filesTotal`, `filesDone`, `currentStep`, `skipped`, `startedAt` and `finishedAt`. Each entry in `skipped` has `courseName`, `part` and `reason`.

| Status | Meaning |
|---|---|
| `RUNNING` | In progress |
| `DONE` | Finished, though some parts may be in `skipped` |
| `LOGGED_OUT` | Canvas asked for a login partway through |
| `FAILED` | Stopped by a problem |
| `REPLACED` | A newer sync took over |
| `EXPIRED` | Ran for more than an hour |

## Canvas sync, from the extension

These accept only the sync's token, in the header `Authorization: Bearer <token>`. A login cookie doesn't work here, and no CSRF token is needed. [Why](../decisions/0004-sync-tokens.md).

| Request | Body | Success |
|---|---|---|
| `PUT /api/canvas/uploads/progress` | JSON: `currentStep`, `filesTotal`, `filesDone` | `204` |
| `PUT /api/canvas/uploads/courses/{canvasId}` | JSON: a whole class | `200`: `filesNeeded`, the Canvas IDs of files to send |
| `PUT /api/canvas/uploads/files/{canvasCourseId}/{canvasFileId}` | The file itself | `204` |
| `POST /api/canvas/uploads/finish` | JSON: `outcome` (`DONE`, `LOGGED_OUT` or `FAILED`), `skipped` | `204`, and the token stops working |

The shape of a class is defined in `CourseUpload.java`. Each of its sections has `items` and `complete`. Items missing from a section are deleted only when `complete` is `true`. HTML that is `null` means Canvas didn't show it, so the earlier copy is kept.

## Field rules

| Field | Rule |
|---|---|
| `email` | A valid address, up to 100 characters. Stored trimmed and lowercase. |
| `firstName`, `lastName` | 1 to 100 characters after trimming |
| `text` of a tip | 1 to 500 characters after trimming |
| `password`, `newPassword` | At least 8 characters and at most 72 bytes |

## Errors

| Status | Meaning |
|---|---|
| `400` | A field is wrong, including an incorrect current password |
| `401` | Not logged in, login failed, or the account no longer exists |
| `403` | The CSRF token is missing or wrong, or the class isn't part of this sync |
| `404` | It doesn't exist, or belongs to another account |
| `409` | The email already has an account |
| `413` | The file is over 100 MB |
| `503` | The local model can't be reached, or gave no usable explanation |

When particular fields are at fault, the response has an `errors` object that maps each field to a message.
