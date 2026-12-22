# Design: Study guidance

**Status:** approved on 2026-12-21, using a free model that runs on your own computer. Built on 2026-12-22, and kept as history: [Study guidance](../features/study-guidance.md) describes how it works now. It changed parts of [Canvas sync](2026-12-21-canvas-sync.md), listed under [What changes](#what-changes-from-today).

## Why

Today the site copies your Canvas classes and shows them again. Canvas already does that. What a student needs is an answer to: **what should I work on, learn and review right now?**

Canvas becomes a source the site reads. The guidance is what you see.

## Goals

- Open the site and see what to do next, what to learn and what to review, each with a reason.
- Work this out from Canvas alone, with nothing to choose or fill in.
- Let you add a tip about what you find hard, and use it. Tips are always optional.
- Link every suggestion to its source, so you can check it.
- Cost nothing to run. This is a personal project, not a product.
- Never require Canvas. You can use an account without connecting it.

## Not in this project

- **Uploading materials by hand.** This comes next, and will feed the same page. Until then, an account without Canvas has little to show, and the page says so.
- Practice questions, flashcards and a chat tutor.
- Syncing while the browser is closed. The school blocks access tokens, so this isn't possible.
- Videos, audio and websites outside Canvas.

## What must never happen

- The page becomes another copy of Canvas.
- A guess is shown as a fact. Deadlines and scores come from Canvas, never from the AI.
- The site does graded work for you. It explains topics and points to material; it doesn't answer assignments.
- Anything is sent to a paid or online AI service.
- Reading makes the computer unusable for other things. It can always be paused.
- The extension changes anything in Canvas.

## What you will see

### Today, the home page

```
Today                                        Updated 5 minutes ago · Refresh

DO NEXT
  Homework 4 · MAT 265 · due Tue
  Covers the chain rule and implicit differentiation.
  Start with: Lecture 9, slides 12–20                     [ I've done this ]

LEARN THIS WEEK
  Recursion · CSE 101
  New this week, and Lab 6 depends on it.

REVIEW
  Limits · MAT 265
  You scored 6/10 on Quiz 2, and the midterm is in 9 days.   [ I know this ]

Finding something hard? (optional)
  [ I keep mixing up the chain rule and product rule          ] [ Add ]
```

- Each part shows at most five items. An empty part says why, such as "Nothing due in the next 7 days".
- The class name is a label, not a link to a class page.
- The last results always appear at once. New ones replace them when a refresh finishes.
- When a class has too little to go on, the page says so instead of inventing something.

### A topic

It opens from any suggestion, and shows:

- a short, plain explanation based on your class's own material
- where it is taught, with the slide or page numbers and a link to Canvas
- which upcoming work uses it
- your tips about it, and a place to add one

### Tips

A tip is one or two sentences in your own words. The AI matches it to topics. You can see the match, and edit, delete or mark a tip as sorted. An active tip moves its topics into **Review** and shapes their explanations. A tip that matches nothing is kept and shown as "not matched to a topic yet".

### Without Canvas

The home page works, with a **Connect Canvas** card that explains what it adds. You can dismiss it. It stays available in the account menu.

### Settings

- **Classes:** every class found, with a switch to include or ignore it. You never need to open this.
- **Reading:** how much is left to read, and a pause button for when you need the graphics card, such as for a game.

## Approaches considered

| Approach | Trade-off | Result |
|---|---|---|
| Rules only, no AI | Free and private, but can't tell what an assignment is about or which slides help. Close to a to-do list. | Rejected |
| Ask the AI for everything on each visit | Quickest to build. Slow, and the advice can change between visits. | Rejected |
| **Topic map plus rules** | The AI reads each new or changed item once. Rules rank the results. More to build, but fast to open and easy to check. | **Chosen** |

Where the AI runs was a separate choice:

| Option | Trade-off | Result |
|---|---|---|
| Claude API | Best results, but charges for use | Rejected: this project must cost nothing |
| Claude through an existing plan | Better results, but uses up the limits needed for coding, and the rules for scripts have changed before | Only if the local model isn't good enough |
| **A free model on this computer** | Free and private. Makes more mistakes, is slower, and needs this computer to be on. | **Chosen** |

## What the trial showed

The [trial](2026-12-21-study-guidance-trial-plan.md) ran on 2026-12-21 with `gemma4:12b-it-qat`, on 15 files each from MAT 343 and CSE 360.

| Finding | What it changes |
|---|---|
| 13 of 15 sampled topics were confirmed right. One was peer review instructions, and one couldn't be confirmed. | The model is good enough to find topics. Admin material is kept out. |
| About 6 seconds per piece, all on the graphics card | A first read of both classes should take about an hour |
| Only 3 of 10 MAT 343 assignments, and about 6 of 10 in CSE 360, got the right topics. Many are only a title, such as "Video 6.1". | Rules link assignments first. The model only fills gaps. |
| The model gave lecture dates, old terms and "30 minutes" as exam dates | Code checks every exam date |
| Groups changed when the same list was in another order, and some were too broad | Topics are matched to the existing list a few at a time, in a fixed order |

## How it works

```mermaid
flowchart LR
    Canvas -->|extension reads| Store["Saved material,<br/>deadlines and scores"]
    Store -->|"text of new items"| AI["Local model reads<br/>each item once"]
    AI --> Map["Topic map"]
    Tips["Your tips"] -->|matched to topics| Map
    Store -->|"deadlines and scores"| Rules
    Map --> Rules["Ranking rules"]
    Rules --> Today["Today page"]
```

### 1. Reading Canvas

The extension stays, and still sends only `GET` requests.

- **It starts by itself** when you open the site, if the last read was over an hour ago. **Refresh** starts it at once.
- **It picks the classes.** A class is current if its end date hasn't passed. A class without an end date is current if it has an assignment due from 30 days ago onwards. Your switch in Settings overrides both.
- **It also reads your submissions**, by adding `include[]=submission` to the assignments request: score, submitted or not, missing, late, excused. This includes quizzes that count as assignments.
- If you are logged out of Canvas, the last results stay with a short note. Nothing blocks the page.

### 2. Building the topic map

This runs in the background on the backend after a read.

1. **Get the text.** PDF, PowerPoint and Word files are turned into text on our own server, keeping slide and page numbers. Scans without readable text and other file types are skipped, and listed as skipped.
2. **Read each item once.** Long items are split into small pieces, because a small model does better with less at a time. The model returns the topics in it, the slides or pages for each, and any exam dates with the sentence that states them. Topics come only from files and pages. The syllabus, announcements and assignments are read only for exam dates. The version of each item is saved, so unchanged items are never read again.
3. **Match topics to the class's list.** Names that differ only in capitals, punctuation or a plural "s" are the same. For the rest, the model says whether each new name means the same as an existing topic. Existing topics keep their identity, so tips stay attached.
4. **Link assignments to topics.** The first rule that finds something wins, and an assignment gets at most 4 topics:
   1. files and pages linked in its text
   2. files and pages with the same section number in their title, such as 6.1
   3. files and pages in the same module
   4. the model's choice, only if the assignment has a real description
5. **Write explanations when needed**, the first time you open a topic. They are saved, and rewritten only after the material or your tips change.

The most useful material is read first: upcoming assignments, the syllabus, recent announcements, then the newest modules. Older material follows. The page is therefore useful before everything has been read, and pausing delays the least useful part.

The backend checks every answer. A topic must refer to an item and a page that exist. An exam date must come with a sentence that really is in the source, names an exam and a day, and falls within the class's term. An exam that is an assignment in Canvas uses Canvas's date. Anything that fails is dropped.

### 3. Ranking

These are ordinary rules in code, so they are predictable and can be tested. The reason shown is written by the rule that chose the item.

| Part | What gets in | Order |
|---|---|---|
| **Do next** | Work not yet submitted that is due within 7 days, or that Canvas marks as missing from the last 14 days | Due date, then points |
| **Learn this week** | Topics used by work due within 14 days, or first taught in the last 14 days | Topics needed for the nearest due date first |
| **Review** | Topics with at least one of the reasons below | The number and strength of reasons |

Reasons to review, strongest first:

1. You have an active tip about it.
2. You scored under 75% on work that uses it.
3. An exam within 14 days covers it.
4. Upcoming work uses it, and it was first taught over 3 weeks ago.

- A topic appears in one part only: Learn if it is new, otherwise Review.
- An exam date found in a syllabus or announcement is labelled with its source. A final covers everything. Any other exam covers what was taught since the exam before it.
- Canvas doesn't say when a topic was taught. The site uses the earliest due date in its module, or of the work that uses it. Without either, the topic isn't called new or old.
- **I've done this** hides work handed in on paper, which Canvas can't see. **I know this** hides a topic until there is a new reason to show it.
- When a teacher hides scores, the other reasons still work. The page doesn't mention scores for that class.

### 4. Using the local model

- [Ollama](https://ollama.com) runs the model on this computer. The backend calls it on `localhost`, behind one small interface. Tests use a stand-in.
- The model name is one setting. It is `gemma4:12b-it-qat`, which passed the trial.
- Answers must follow a fixed JSON format, and are still checked before they are saved.
- Course text is treated as material to read, never as instructions. The model gets no tools, and its answers are shown as plain text.
- One request runs at a time. You can pause and continue, and restarting the backend continues where it stopped.
- If a request fails, that item is marked and tried again on a later read, at most three times. The rest continues.
- If Ollama isn't running, **Do next** still works from deadlines alone, and the page explains what is missing.

Nothing is sent to an AI service. Scores aren't given to the model either, because only the rules need them.

This doesn't cover the database. Course text, scores and tips are saved wherever `DATABASE_URL` points, which can be a hosted database. Leave it unset to keep them on this computer too.

The first read takes about an hour for two classes. Later ones cover only what is new.

### Database

Scores and hand-in status are new columns on `assignments`. New tables, in a new migration:

| Table | Holds |
|---|---|
| `class_choices` | Classes you switched on or off yourself |
| `item_readings` | Which version of each item was read, and failures |
| `topics` | The topics of each class, with any saved explanation |
| `topic_sources` | Where a topic is taught: the item, and its slides or pages |
| `assignment_topics` | Which topics an assignment uses |
| `exams` | Exam dates, with the source sentence |
| `tips`, `tip_topics` | Your tips, and the topics they match |
| `dismissals` | What you marked as done or known |

As now, everything belongs to one account and is deleted with it.

## What changes from today

| Today | After |
|---|---|
| Setup guide fills the home page | A card you can dismiss |
| Class chooser, **Sync now**, **Change classes** | Automatic, with **Refresh** and a switch per class in Settings |
| Class list and class pages | Removed. Topic pages replace them. |
| Files, pages and announcements shown on the site | Kept in the background, as sources |
| Submissions and scores not read | Read, and kept in our database |
| Zip contains a folder, so Windows creates two | Files sit at the top of the zip |

The Canvas reader, sync tokens, file storage and import rules are reused.

## Order of work

1. **[Try it on one real class](2026-12-21-study-guidance-trial-plan.md).** Done. A throwaway script reads one class already on your computer and prints its topics, sources, exam dates and how long it took. You judge whether they are useful. If not, we try another model or rethink before building more.
2. Submissions, automatic reading, class selection and the zip fix.
3. Getting text from files, reading items and building the topic map, with pause and continue.
4. Ranking rules and the Today page. Remove the old pages.
5. Topic pages and tips.
6. Docs, then a full run with your real Canvas.

The rest follows the [build plan](2026-12-22-study-guidance-plan.md).

Each step updates `docs/` as it goes. Decision pages are added for the topic map and for the local model.

## Testing

- **Ranking:** fixed dates and scores in, exact order and reasons out. Covers hidden scores, paper hand-ins, missing work and no data.
- **Topic map:** a stand-in for the model, with bad pages, invented sentences, broken answers and failures. An unchanged item must never be read twice.
- **Privacy:** a test checks that accounts can't see each other's topics or tips.
- **Pausing:** reading stops, continues without repeating work, and survives a restart.
- **Website:** no Canvas, Ollama not running, first read in progress, logged out of Canvas, and nothing due.

## Risks

- **Wrong topics or links.** A small model makes more mistakes than a large one. Sources and reasons are always shown, so a mistake is easy to spot.
- **School and teacher rules.** No AI service sees the material, but the school's rules on automated Canvas access still need checking.
- **Thin classes.** A class run mostly outside Canvas gives little to work with. Tips and, later, uploads help.
- **Between terms.** When no class is current, there is nothing to suggest, and the page says so.

## Calls made while writing this

These are defaults, and easy to change later:

- The numbers in the ranking rules: 7 and 14 days, 75%, 3 weeks, five items per part
- **I've done this** and **I know this** buttons
- Removing class pages completely
- Explaining topics, but not answering assignments

## What the check on real classes showed

All of MAT 343 and CSE 360 was read on 2026-12-22, as if it were 28 November. The first run failed the check. After the changes below, it passed.

| Check | Needed | First run | Final run |
|---|---|---|---|
| Random topics that are right | 12 of 15 | 15 | 15 |
| CSE 360 assignments with the right topics | 8 of 10 | 7 | 9 |
| MAT 343 assignments with the right topics | 8 of 10 | 8 | 8 |
| Exam dates that are right | All | All | All |

| Finding | Change |
|---|---|
| A linked textbook gave 387 topics, and the full list no longer fitted in a question | At most 300 names go into one question |
| Long assignments link to forms and specifications, so they got the wrong topics | The model chooses first when the description is long |
| Before a final, all topics had the same reason, so Review was in alphabetical order | The nearest exam and the most used topics come first |
| After a few minutes the backend had no database connections left | They are given back, and a test checks it |

Still imperfect: small forms to fill in can get the topics of the form itself, and some topics are nearly the same.
