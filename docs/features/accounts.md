# Accounts

You can create an account, log in, stay logged in after a reload, and log out. The backend can also change a name or password and delete an account, but the website has no page for those yet.

Exact requests and responses are in the [API reference](../reference/api.md).

## Creating an account

1. The website sends the name, email and password.
2. The backend trims the names. It trims the email and makes it lowercase, so `Ada@Example.com` and `ada@example.com` are the same account.
3. It checks each field. Passwords need at least 8 characters and at most 72 bytes.
4. It hashes the password with bcrypt and saves the account.
5. The website then logs in with the same details, so you don't type them twice.

**Why 72 bytes:** bcrypt can't use more than that. A clear limit is better than quietly ignoring the end of a password. Bytes matter because some characters, such as emoji, take up several.

**Why email uniqueness is checked twice:** the service checks first, to give a helpful message. Two people could still register the same email at the same moment, so the database also enforces it.

## Logging in

```mermaid
sequenceDiagram
    participant Web as Website
    participant API as Backend
    Web->>API: POST /api/auth/login (email, password)
    API->>API: Compare the password with its hash
    API-->>Web: 204 and a session cookie
    Web->>API: GET /api/users/me
    API-->>Web: Your profile
```

- The browser sends the session cookie automatically from then on. See [why sessions were used](../decisions/0001-cookie-sessions.md).
- The session holds your account ID rather than your email. An ID never passes to another account.
- A wrong password and an unknown email give the same message, so the login form doesn't reveal who has an account. The sign-up form does say when an email is taken.
- Login takes form fields instead of JSON, because that is what Spring Security's built-in login expects.

## Protection against forged requests

A browser attaches cookies even when another website triggers the request. To stop other sites from acting as you, every request that changes something must repeat a token:

1. The backend sets a cookie named `XSRF-TOKEN`.
2. The website copies its value into the `X-XSRF-TOKEN` header.
3. The backend refuses the request with `403` if they don't match.

Another website can't read the cookie, so it can't fill in the header. `frontend/src/api/client.ts` does this for every request, and fetches a token first if the cookie is missing.

## Changing a password or deleting an account

Both ask for the current password, so someone who finds your computer unlocked can't take over or delete the account.

Deleting an account logs you out. Sessions on other devices stop working too, because each profile request looks up the account and finds it gone.

## Known limits

- Changing a password does not log out your other devices.
- There is no password reset, email confirmation or limit on login attempts. These should be added before the site is public.
- Sessions are held by the running backend and not in the database, so restarting it can log people out.

## Where the code is

| Job | File |
|---|---|
| Login, logout and access rules | `backend/.../config/SecurityConfig.java` |
| Account rules | `backend/.../user/UserService.java` |
| Finding an account at login | `backend/.../user/LoginUserDetailsService.java` |
| Password rules | `backend/.../user/dto/ValidPassword.java` |
| Login and sign-up page | `frontend/src/auth/AuthPage.tsx` |
| Requests from the website | `frontend/src/api/users.ts`, `client.ts` |
| Tests | `backend/.../user/UserApiTests.java`, `frontend/src/App.test.tsx` |
