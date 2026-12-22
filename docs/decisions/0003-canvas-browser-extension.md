# 3. Read Canvas through a browser extension

**Status:** chosen, not built. A [test on the school's Canvas](../designs/2026-12-21-canvas-sync.md#what-the-test-showed) worked on 2026-12-21.

## Problem

Classes and materials should arrive from Canvas without manual uploads. Canvas normally allows this through an access token, but the school doesn't let students create one.

## Options

| Option | For | Against |
|---|---|---|
| Access token | The website could sync by itself | Not allowed by the school |
| App approved by the school | Official, and the most reliable | Needs approval from Canvas administrators |
| **Browser extension** | Reads what your login can open, with no token | Only syncs when you start it, and must be installed |
| Calendar link | Easy and automatic | Mostly due dates, with almost no study material |
| Manual upload | Always works | The work this feature is meant to remove |

## Choice

A browser extension, built in this project alongside the website. It sends only read requests, and your Canvas password and cookies stay in the browser.

The website explains that the extension is needed and guides you through installing it.

## Cost

- There is no syncing while the browser is closed.
- It supports Chrome and Edge first. Other browsers need more work.
- This is less official than a token, so a Canvas update could break it. Canvas-specific code stays inside the extension to keep fixes small.
- The school's rules on automated access need to be checked. A school that turns off tokens may have a wider policy.
- Most classes hide their full list of files, so the extension has to find files through modules and links. A file that isn't linked anywhere will be missed.
