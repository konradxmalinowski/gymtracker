# Design

GymTracker is used one-handed, between sets, with the phone at arm's length. Every screen is judged by that moment first.

## Idea

A paper logbook on a squat rack. Lifters count sets with tally marks, so the app does too: **one mark is one set**, wherever sets appear.

| Mark | Meaning |
|---|---|
| Thin grey stroke | planned |
| Green stroke | completed |
| Every fifth stroke | crosses the four before it |

The mark is drawn by `Tally` in `ui/components`. It is never decoration: if no sets are being counted, there is no tally.

## Rules

- One focal point per screen. Only that element sits on a `Panel`; everything else lies flat on the page and is separated by a rule and a heading.
- Teal is what can be acted on, green is a completed set, amber is a record. Improvement and decline are written with a sign, not a colour.
- A number never stands alone. It comes with the previous value, a target or an average.
- Numerals are condensed and tabular. Words use the system typeface.
- Motion only follows a change the lifter caused: a set logged, an exercise opened.

## Screens

| Tab | Question it answers | Focal point |
|---|---|---|
| Today | What am I training next? | The next workout with its exercises and planned sets |
| Training | What is my plan, what have I done? | The active plan, or the history |
| Exercises | How do I do this, how am I doing at it? | The search and its filters |
| Progress | Am I getting better? | This period against the one before |
| Profile | How is the app set up, is my data safe? | None: a list of settings |

### Workout

The list is the log, the console at the bottom is the control. The console holds one set at a time: its last result, weight and repetitions with steppers, the rest countdown and **Log set**. Logging a set loads the next one. Only the exercise being trained is open; the others take one row. Tapping any set loads it into the console, so a finished set is corrected where it was entered.

A finished workout is edited as a table (`SetTable`), because then all sets change together and nobody is in a hurry.
