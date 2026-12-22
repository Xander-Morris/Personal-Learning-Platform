# Study Guidance Trial Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to carry out this plan task by task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Find out whether a free local model can turn one real class into useful topics, before anything is built on that idea.

**Architecture:** One throwaway Python script reads a synced class from the database and the file folder, asks a model in Ollama about each piece, checks the answers, and writes a report. The website, backend and extension aren't touched.

**Tech Stack:** Ollama with `gemma4:12b-it-qat` (7.2 GB download), and Python 3.13 run by `uv` with `psycopg[binary]`, `pypdf`, `python-pptx`, `python-docx` and `beautifulsoup4`.

**Spec:** [Study guidance design](2026-12-21-study-guidance.md), step 1 under "Order of work"

## Global Constraints

- It costs nothing. Only `http://localhost:11434` is called for AI.
- The database is only read. The connection is opened with `default_transaction_read_only=on`.
- The database address and password are never printed.
- The script is `scripts/topic_trial.py`. It is never committed, and is deleted once the trial is decided.
- Reports contain course text, so they go in `~/.learning-platform/trial/`, outside the project.
- Course text is material to read, never instructions. The model gets no tools.

## Review Focus

These would make the trial misleading, so the report must show each one:

1. A PDF with no readable text: counted as "no text", not as "no topics".
2. A piece cut off because it was too long: counted as a failure, not accepted.
3. A slide number or quoted sentence that doesn't exist: counted as invented.
4. The model running partly on the processor: shown, because the time would be wrong.
5. A class with few files or old dates: shown, so a thin class isn't blamed on the model.

---

### Task 1: Set up the model

- [ ] **Step 1:** Install Ollama from [ollama.com/download](https://ollama.com/download) and run `ollama pull gemma4:12b-it-qat`.
- [ ] **Step 2:** Send one request to `/api/chat` with `stream: false`, `think: false`, a small JSON schema in `format`, and `options: {num_ctx: 8192, temperature: 0}`. Expected: `message.content` is valid JSON and `done_reason` is `stop`. The context size must be set, because Ollama's default for this card is only 4,096 tokens.
- [ ] **Step 3:** Run `ollama ps`. Expected: `PROCESSOR` shows `100% GPU`. If not, lower `num_ctx` to 6144 and check again.

### Task 2: Read one class

**Produces:** `pieces: list[Piece]`, where `Piece` has `item_id`, `kind`, `title`, `url`, `first_page`, `last_page` and `text`.

- [ ] **Step 1:** `--list` prints each synced class with its number of assignments, stored files and latest due date. Read `DATABASE_URL` from `backend/.env`, in either form the README allows.
- [ ] **Step 2:** Choose the class with you. It should be one you know well enough to judge.
- [ ] **Step 3:** Collect the syllabus, the 10 assignments with the latest due dates, the 5 newest announcements, and up to 15 files from the last modules that have any. Files open from `~/.learning-platform/files/<storage_key>`.
- [ ] **Step 4:** Extract the text with slide or page numbers, and split it into pieces of at most 12,000 characters, only between pages or paragraphs.
- [ ] **Step 5:** `--dry-run` prints the pieces, and the files without text. Expected: slide numbers match when one file is opened by hand.

### Task 3: Ask the model and check it

- [ ] **Step 1:** For each piece, ask for this shape:

```json
{
  "topics": [{ "name": "Chain rule", "summary": "One sentence.", "pages": [12, 13] }],
  "exams": [{ "name": "Midterm", "date": "2027-03-04", "sentence": "Copied exactly from the text." }]
}
```

- [ ] **Step 2:** Drop and count topics whose pages aren't in the piece, exams whose sentence isn't in the text (ignoring spacing), and answers where `done_reason` isn't `stop`.
- [ ] **Step 3:** Merge topic names for the class in one more request, which returns groups of the numbers given to it. Drop and count unknown numbers.
- [ ] **Step 4:** For each of the 10 assignments, ask which merged topics it uses, again by number.
- [ ] **Step 5:** Save each answer as it arrives, so an interrupted run continues where it stopped.

### Task 4: Report and decide

- [ ] **Step 1:** Write `report.md` with:
  - a sample **Today** page, using real due dates, and counting back from the last due date if the class is over
  - every topic, with links to its sources
  - assignments with their topics, and exam dates with their sentences
  - counts for everything under Review Focus
  - seconds per piece, and the estimated time to read all current classes
- [ ] **Step 2:** Check 15 random topics against their sources and report how many are right.
- [ ] **Step 3:** You read the report and decide. My suggested bar:

| Question | Good enough |
|---|---|
| Are the topics right and specific? | At least 12 of the 15 checked |
| Do assignments point to the right topics? | At least 8 of 10 |
| Are exam dates right? | All that are shown |
| Is the first read bearable? | Overnight at most |
| Would the sample Today page help you? | Your call, and the one that matters most |

- [ ] **Step 4:** If it falls short, try `qwen3-vl:8b` or smaller pieces once. If that fails too, go back to the design.
- [ ] **Step 5:** Add the results to the design, delete the script and the reports, and write the build plan for the remaining steps.
