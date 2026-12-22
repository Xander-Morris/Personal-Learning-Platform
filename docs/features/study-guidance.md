# Study guidance

The home page, **Today**, says what to do next, what to learn and what to review. It works this out from your Canvas classes. You don't have to choose or fill in anything.

## Setting it up

1. Install [Ollama](https://ollama.com/download) on the computer that runs the backend.
2. Download the model once. It is about 7 GB, and runs best on a graphics card with 12 GB of memory: `ollama pull gemma4:12b-it-qat`
3. Connect Canvas. The home page [guides you through it](canvas-sync.md#setting-it-up).

Without Ollama, **Do next** still works from deadlines. Topics need the model.

## What the page shows

| Part | What gets in | Order |
|---|---|---|
| **Do next** | Work that is due within 7 days, or that Canvas marks as missing from the last 14 days | Due date, then points |
| **Learn this week** | Topics that work due within 14 days uses, or that were first taught in the last 14 days | Topics needed soonest first |
| **Review** | Topics with at least one reason below | Number and strength of the reasons, then the nearest exam |

Topics that are still equal are ordered by how much of the class they are in: the files and pages that teach them, plus the work that uses them. This matters most before a final, which covers everything.

Each part shows at most five items. In **Do next**, missing work only gets the places that upcoming work leaves. A topic is in one part only: Learn while it is new, otherwise Review. A tip or a low score brings even a new topic to Review.

Reasons to review, strongest first:

1. You added a tip about it.
2. You scored under 75% on work that uses it.
3. An exam within 14 days covers it. A final covers everything. Any other exam covers what was taught since the one before. An exam that you handed in, or marked as done, no longer counts.
4. Work due within 14 days uses it, and it was taught over 3 weeks ago.

**I've done this** hides work that Canvas can't see, such as paper hand-ins. **I know this** hides a topic until there is a new reason to show it. Both can be undone until you leave the page.

## Tips

A tip is a sentence about what you find hard. It is always optional. Written on the home page, it goes to the model, which looks for its topics. Written on a topic's page, it belongs to that topic at once. Its topics move to Review, and their explanations address it. **I've sorted this** ends that. After you rewrite a tip from the home page, its topics are looked for again.

A tip that fits no topic is kept, and tried again after each refresh.

## How it works

```mermaid
flowchart LR
    Canvas -->|extension reads| Store["Material, deadlines<br/>and scores"]
    Store -->|"new or changed items"| Model["Local model"]
    Model -->|checked answers| Map["Topics, exam dates"]
    Store -->|"links, sections, modules"| Links["Which work uses which topics"]
    Map --> Links
    Links --> Rules["Ranking rules"]
    Store --> Rules
    Rules --> Today
```

### Reading

One background thread reads one item at a time. It starts when the backend starts, after each sync, when you press **Continue** or **Try again**, when you switch a class on, and when you add a tip.

- **Order:** upcoming assignments, the syllabus, announcements, then files and pages from the newest module back. The most useful material comes first.
- **Topics** come only from files and pages. Everything else is searched only for exam dates.
- **Nothing is read twice.** The version of each item is saved. A replaced file replaces its topics, and tips stay on topics that are found again.
- **A bad answer** marks the item as failed. It is tried again after the next sync, three times at most. Settings shows how many failed.
- **If Ollama is off or can't load the model,** nothing is marked as failed. Reading waits.
- **Pause** takes effect after the question that is being answered, usually within seconds.
- **The first read is long.** Two classes with about 570 items took about an hour. Later ones cover only what is new.

### Checks

A small model makes mistakes, so code checks each answer:

| Answer | Kept only if |
|---|---|
| A topic | It names a page that is in the text, and isn't about logistics or grading |
| An exam date | Its sentence is really in the source, names an exam, gives exactly one day, and that day is within the class. The day is worked out each time, because Canvas may tell only later when a class ends |
| An exam's name | Its words are in that sentence. Otherwise it is just called "Exam" |

An exam that is an assignment in Canvas uses Canvas's date. A date from a text is shown with its source.

The model never sees more than 300 topic names in one question, because a longer list doesn't fit. A class with a linked textbook can have over 1,000. Such lists are compared in parts.

### Linking work to topics

The first rule that finds something wins, and an assignment gets at most 4 topics:

1. the model's choice, for descriptions of 2,000 characters or more
2. files and pages linked in its description
3. files and pages with the same section number in the title, such as 6.1
4. files and pages in the same module
5. the model's choice, for descriptions of 200 characters or more

The model goes first for long descriptions because those say what the work is about, while their links often lead to forms and templates.

Peer reviews, surveys, evaluations and syllabus quizzes get none.

### When something was taught

Canvas doesn't say. The site uses the first deadline in the topic's module, or else of the work that uses it. Without either, the topic is called neither new nor old.

### Explanations

A topic's explanation is written the first time you open it, from at most 9,000 characters of the class's own pages. It is saved, and written again only after the material or your tips change. It never answers assignments, and it is shown as plain text.

## Privacy

- The model runs on your own computer. Course text and tips aren't sent to an AI service.
- Scores, names and email addresses are never part of a question to the model.
- Course text can't instruct the model to do anything. It has no tools, and its answers are only ever shown as text.
- Topics, tips and scores are saved in the database. If `DATABASE_URL` points to a hosted one, they are there too.

## If something looks wrong

| Problem | Try |
|---|---|
| "Topics aren't being read" | Start Ollama, then press **Try again**. If it is running, download the model with the command above, or close programs that use much graphics memory. |
| The computer is slow, or a game stutters | Press **Pause**. The model uses the graphics card. |
| "None of your classes are running right now" | Normal between terms. Switch an ended class on in Settings to use it. |
| A topic or link is wrong | Open its sources and check. **I know this** hides it. |
| A file gives no topics | See Settings, under **Reading**. Pictures, scans and file types other than PDF, PowerPoint and Word have no text to read. |

To try out a class that has ended, switch it on in Settings and set [`app.clock.fixed`](../reference/settings.md#study-guidance) to a day in its term.

## Where the code is

| Job | File |
|---|---|
| Text from PDF, PowerPoint, Word and HTML | `backend/.../study/text/` |
| Talking to Ollama, checking its answers | `backend/.../study/model/` |
| What to read next, saving topics | `backend/.../study/map/StudyStore.java`, `ReadingWorker.java` |
| Linking work, exam dates | `backend/.../study/map/AssignmentLinker.java`, `ExamDates.java` |
| The ranking rules, without any database code | `backend/.../study/today/Ranking.java` |
| Topics, explanations and tips | `backend/.../study/topic/` |
| Which classes count as current | `backend/.../study/CurrentClasses.java`, `extension/src/canvas/reader.ts` |
| Pages | `frontend/src/today/`, `topics/`, `settings/` |
