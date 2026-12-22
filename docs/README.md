# Documentation

The Personal Learning Platform turns course materials into a connected learning system. These pages explain how it works and why it is built this way. To install and run it, see the [project README](../README.md).

## Start here

1. [Architecture](architecture.md): the parts of the system and how a request moves through them
2. [Accounts](features/accounts.md): the one feature that is finished, followed from screen to database
3. [Decisions](decisions/README.md): the major choices, their alternatives and their costs
4. [Canvas sync design](designs/2026-12-21-canvas-sync.md): what is being built next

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
| Canvas sync | Designed and tested on the school's Canvas; [planned](designs/2026-12-21-canvas-sync-plan.md) |
| Manual uploads | Planned |
| Reading and searching materials | Planned |
| Concepts and how they connect | Planned |
| Practice and review | Planned |

## Keeping the docs useful

- Update the docs in the same change as the code.
- **`features/`** explains how one feature works. **`reference/`** lists exact details. **`decisions/`** records why a choice was made. **`designs/`** holds proposals from before something was built.
- Put each fact on one page and link to it from the others.
- Say clearly when something is planned rather than built.
- Designs are history. Once a feature exists, its feature page is the one to trust.
