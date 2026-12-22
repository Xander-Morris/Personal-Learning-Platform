# 5. Keep files outside the database

**Status:** chosen, not built.

## Problem

Slides and textbook chapters can be many megabytes each. They need a home that works on one computer now and with cloud hosting later.

## Options

| Option | For | Against |
|---|---|---|
| Inside PostgreSQL | One thing to back up | Large files make the database and its backups big and slow |
| Cloud object storage now | Ready for hosting | An extra account, cost and setup before it is needed |
| **Local folder behind a storage interface** | Nothing to set up, and it can be replaced later | Files and database are backed up separately |

## Choice

PostgreSQL stores the details of each file, such as its name, size and class. The contents go in a local folder outside the project, so they can never be committed by accident. The rest of the code uses a small storage interface, so cloud storage can replace the folder later without other changes.

## Cost

- A file and its database record can get out of step, for example after a crash. The code must handle a missing file.
- Deleting an account has to delete its files as a separate step.
- Moving to the cloud will mean copying existing files.
