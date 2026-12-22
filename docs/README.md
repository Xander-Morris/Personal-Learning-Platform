# Documentation

The Personal Learning Platform turns course materials into a connected learning system. These pages explain how it works and why it is built this way. To install and run it, see the [project README](../README.md).

## Start here

1. [Architecture](architecture.md): the parts of the system and how a request moves through them
2. [Accounts](features/accounts.md): how login works, followed from screen to database
3. [Study guidance](features/study-guidance.md): how the home page knows what to do, learn and review
4. [Canvas sync](features/canvas-sync.md): how class material gets here from Canvas
5. [Decisions](decisions/README.md): the major choices, their alternatives and their costs

## Look something up

| Question | Page |
|---|---|
| Which requests does the backend accept? | [API](reference/api.md) |
| What is stored, and how do I change it? | [Database](reference/database.md) |
| Which settings exist, and where do they go? | [Settings](reference/settings.md) |

## What is built

| Part | Status |
|---|---|
| Accounts and login | Built |
| Canvas sync | Built. Tested with a stand-in Canvas; a full sync of the real one is still to be done |
| Manual uploads | Planned |
| Today page, topics and tips | Built |
| Searching materials | Planned |
| How concepts build on each other | Planned |
| Practice questions | Planned |

## Keeping the docs useful

- Update the docs in the same change as the code.
- **`features/`** explains how one feature works. **`reference/`** lists exact details. **`decisions/`** records why a choice was made. **`designs/`** holds proposals from before something was built.
- Put each fact on one page and link to it from the others.
- Say clearly when something is planned rather than built.
- Designs are history. Once a feature exists, its feature page is the one to trust.
