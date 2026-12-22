# 6. Let a model find topics, and let rules choose

**Status:** in use.

## Problem

The site should say what to do, learn and review. Deadlines and scores are facts from Canvas. What a lecture or an assignment is about is only in its text.

## Options

| Option | For | Against |
|---|---|---|
| Rules only | Free, quick and predictable | Can't tell what an assignment is about. Close to a to-do list. |
| Ask a model for advice on each visit | Quickest to build | Slow, and the advice can change between visits for no clear reason |
| **A model finds topics once, rules rank them** | Opens fast, and every suggestion can be explained and tested | More to build |

## Choice

A model reads each item once and saves its topics. Ordinary code links them to assignments and ranks them. The rule that picks something also writes the reason you see, so the reason is always the true one.

A trial on two real classes changed the plan. The model found good topics, but linked only 3 of 10 assignments correctly in one class, because many are just a title such as "Video 6.1". Links, section numbers and modules now decide first. The model also gave review sessions and old terms as exam dates, so code checks each date.

## Cost

- Wrong topics are still possible. Sources are always shown, so you can check.
- The limits in the rules, such as 14 days and 75%, are judgement calls.
- Exams that a text describes unclearly are left out, because a wrong date is worse than none.
