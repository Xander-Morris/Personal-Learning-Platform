# 1. Keep logins in cookie sessions

**Status:** in use. Written down after it was built.

## Problem

After you log in, each request has to show who you are.

## Options

| Option | For | Against |
|---|---|---|
| **Session cookie** | Page scripts can't read it, it can be ended at once, and Spring Security supports it directly | Needs CSRF protection, and the backend must remember sessions |
| Signed token (JWT) in browser storage | The backend remembers nothing, and it suits many separate services | A malicious script could steal it, and it is hard to cancel before it expires |

## Choice

Session cookies. There is one website and one backend, so a JWT's main strength isn't needed. Logging out really ends the session, and the login can't be copied out by a script on the page.

## Cost

- Changing requests need a [CSRF token](../features/accounts.md#protection-against-forged-requests).
- Sessions live in the running backend. Running several copies would need a shared session store.
- Clients on another address can't easily share the login. This is why Canvas sync has [its own token](0004-sync-tokens.md).
