# Decisions

One short page for each choice that would be costly to reverse or that a newcomer might question. Each covers the problem, the options, the choice and why, and what it costs.

| # | Decision | Status |
|---|---|---|
| 1 | [Keep logins in cookie sessions](0001-cookie-sessions.md) | In use |
| 2 | [Change the database only through Flyway](0002-flyway-migrations.md) | In use |
| 3 | [Read Canvas through a browser extension](0003-canvas-browser-extension.md) | In use |
| 4 | [Give each Canvas sync its own token](0004-sync-tokens.md) | In use |
| 5 | [Keep files outside the database](0005-file-storage.md) | In use |
| 6 | [Let a model find topics, and let rules choose](0006-topic-map-and-rules.md) | In use |
| 7 | [Run the model on this computer](0007-local-model.md) | In use |

Decisions 1 and 2 were written down after the code existed. Their reasoning is based on the code and on general trade-offs, not on notes from the time.

When a decision changes, add a new page and mark the old one as replaced. The old reasoning is still worth keeping.
