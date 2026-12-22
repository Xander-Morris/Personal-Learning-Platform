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

Every request except `GET` also needs the `X-XSRF-TOKEN` header, [explained here](../features/accounts.md#protection-against-forged-requests).

## Field rules

| Field | Rule |
|---|---|
| `email` | A valid address, up to 100 characters. Stored trimmed and lowercase. |
| `firstName`, `lastName` | 1 to 100 characters after trimming |
| `password`, `newPassword` | At least 8 characters and at most 72 bytes |

## Errors

| Status | Meaning |
|---|---|
| `400` | A field is wrong, including an incorrect current password |
| `401` | Not logged in, login failed, or the account no longer exists |
| `403` | The CSRF token is missing or wrong |
| `409` | The email already has an account |

When particular fields are at fault, the response has an `errors` object that maps each field to a message.
