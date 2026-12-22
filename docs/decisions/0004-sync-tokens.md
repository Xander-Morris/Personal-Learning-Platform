# 4. Give each Canvas sync its own token

**Status:** chosen, not built.

## Problem

The extension has to upload to your account, so the backend must know whose account it is.

## Options

| Option | For | Against |
|---|---|---|
| Reuse the website's login cookie | Nothing new to build | Gives the extension full control of the account, and needs access to cookies |
| Permanent key for the extension | Set up once | Works until someone cancels it, so a leak is serious |
| **New token for each sync** | Can do one thing, for a short time | The website has to start each sync |

## Choice

When you press Sync, the website asks the backend for a random token and passes it to the extension. The token works for one hour and can only upload to that one sync. The backend stores a hash of it, so a leaked database doesn't reveal usable tokens.

## Cost

- A sync has to begin from the website, not from the extension.
- A sync that takes more than an hour has to be started again. Files that already arrived won't be sent twice.
