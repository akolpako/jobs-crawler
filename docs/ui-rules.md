# Interface rules

Decisions of the owner for the look, the words and the behaviour of every screen. Read this file whole before any change of the interface. How a screen looks now is in its code, its tests and on the test stand; where a screen differs from these rules, the rules win. Components, catalogs and lint: [ui/CLAUDE.md](../ui/CLAUDE.md). Tests: [testing.md](testing.md).

## Every page

1. One fact, one place per screen. A count or status shown on a tile, row or badge is not repeated as text beside it; the detail goes into the bubble.
2. No captions or fact lines under the pipeline stage tiles. Details: the bubble of the tile and the stage's own screen.
3. A heading has no explanatory sub-line. "How it works" is one collapsed hint per screen; a sentence that explains the system goes into the empty state of its list or the bubble of its element. A list title has a line under it only when that line is the state or the bounds of the list ("Taken down in the last 30 days while it waited here.").
4. A problem is one sentence (what stopped and why) plus one button named after the fix: "Evaluation stopped: Anthropic rejected the API key." [Replace key]. No "go to X" in the sentence when the button goes there. An error code stands in brackets at the end, never first.
5. Defaults and zeros are not printed ("ok", "any time", "0 closed"). A row speaks only when it differs: "blocked on page 2 · next after 12:00". A section with nothing in it is left out, not printed empty ("not recorded", "no link", "—").
6. A chip names what was found in the vacancy ("Senior with ownership"), up to three words; the rule's name and full text are in the bubble. Where the API gives no such phrase, the chip is the short name of the user's own rule (its label, or its text up to the colon) and never says more than the rule.
7. Long generated text (company brief, recommendation, proposal, check list) is one sentence, up to three facts and a collapsed "More…" that holds only what they do not say. Passed checks collapse into a count.
8. A tooltip is the bubble: it opens on hover, on keyboard focus and on tap. A native `title` is never the only carrier of a fact.
9. One date format: "11 Nov", "Nov 2026", "yesterday 15:58", with the year only when it is not this one. A period ("today", "last 30 days") stands once, in the heading of its block.
10. Text sizes only from the type scale, charts included; a chart is drawn one to one, never scaled down.
11. Phone (under 900px, touch): everything that waits for the user is visible without sideways scrolling; buttons, segments and icon buttons are 40–44px tall; no key letters in buttons. Desktop does not change.
12. Budget: about 280 visible words on a stage screen at 1440 with the pane open.
13. A pattern solved once is reused as it is, not solved again in another way. A pane that shows a rated vacancy is the Review pane: actions, "Why <band>" with the score in the heading and the breakdown in its bubble, the chips and the red flag, the facts, the company, the text.
14. Meaning never by colour alone: an icon, a glyph, a word or a dot carries it too.
15. Counts from a thousand are written short ("15.6k"); a count over 99 in a mark reads `99+`. The exact number is in the bubble.

## Words

One word per thing, on every screen. All words are in the catalogs (`ui/src/app/i18n/`): look there before you add one. These are the ones that are easy to get wrong:

| Thing | Word |
|---|---|
| Claude Code run by `/jobs` | agent |
| The server evaluating with the API key | built-in evaluation |
| Who rated | "By: Agent" / "By: Built-in evaluation" |
| Vacancies not yet evaluated | "wait for evaluation", in the funnel "to evaluate" (neutral: true for both) |
| A vacancy whose text is loaded / is not | Fully loaded / Not loaded yet |
| Dropped by a title rule or by a hard rule | filtered (the bubble says which) |
| Evaluate lists | Filtered / To evaluate / Rated; "Skipped" is a mark inside To evaluate |
| Funnel columns | Found / Fully loaded / Rated / Shortlisted / Applied (states, not stage names) |
| Funnel legend | waiting / out |
| Title-filter lists (Settings, Onboarding) | Pass words / Fail words |
| The day an application went out, its column and status | Applied |
| No reply to an application | No answer |
| A new entry of an application | Add event; "Add note" on a final status |
| Two postings that are not duplicates | Different (the system found it) / Not a duplicate (the user decided it) |

Russian and German name these things one way each:

| English | Russian | German |
|---|---|---|
| waits for evaluation | ждёт оценки | wartet auf die Bewertung |
| filtered | отсеяна | aussortiert |
| CV | CV | Lebenslauf |
| skipped | пропущена | übersprungen |
| let through (by the title filter) | прошла фильтр (названий) | durchgelassen |
| Collect / Evaluate / Review / Prepare / Applied (the stages) | Сбор / Оценка / Просмотр / Подготовка / Отклики | Sammeln / Bewerten / Sichten / Vorbereiten / Beworben |
| Title filter | Фильтр названий | Titelfilter |

## Layout

- **Frame.** A strip of the five stages on top (every screen but Digest, whose large flow does the same job), a rail of icons on the left, and the sheet. A stage screen splits the sheet into a side panel, a list and a reading pane. A screen with one table and no navigation has no side panel; a screen that is one column is the sheet alone.
- **No frame in a frame.** Regions are parted by hairlines, not by cards with shadows; a list is ruled rows from edge to edge, a block is a section under a hairline. Only a card that stands for one thing (a source, a rule group, a proposal) keeps a frame. A form page that is read line by line is at most 760–820px wide.
- **Nothing moves once it is drawn:** not when data arrives, not when a choice is made (a chosen chip changes its colour, not its box), not when a hint opens. Until the reads a screen needs have answered or failed, it shows its title and one loading line; then its blocks come together.
- **Scrolling.** List and pane scroll separately; rail and side panel are sticky. Something stuck to the bottom of the window keeps its room (`scroll-padding-bottom` of its height), so a control reached by Tab is never under it.
- **The error of a failed start** has a row of its own under the strip (on Digest under the flow) and covers no stage and no button at any width. Only the last error is shown.
- **A row of a vacancy list** shows the role in up to two lines, then an ellipsis, with the whole role in its bubble; company and place follow in one line, the company cut first, a date never.
- **Key hints** are a strip at the bottom of the sheet, folded behind "Keys ?". It names only the keys that do something now.
- **Headings.** Every screen has one `h1` and skips no level; a title that is not visible on a phone stays for a screen reader. The first Tab stop is "Skip to content".

| Width | Change |
|---|---|
| from 1180px | the full layout; the key strip (with a mouse) |
| under 1180px | the reading pane goes under the list, and is not drawn when empty; side lists may become a row of tabs with an "Other ▾" menu |
| under 900px | one column: the rail becomes a top row of icons, the side panel a row of tabs or tiles, its cards hidden; the pane opens inline under the tapped row and drops what the row already says |
| under 600px | pairs and side-by-side fields stack; a `wide` table column is left out and another cell carries its words |

At 390px nothing scrolls sideways but a table that is its own scrolling region. A row of tabs that does not fit shows each tab as its letter or icon and count, only the selected one with its name.

## Colour and type

Every colour, size, radius and curve is a token of `:root` in `ui/src/styles.css`, which is also the Tailwind theme. Use the token, never a literal value; a new colour is one `light-dark()` value.

- **Violet** (`--accent*`, `--btn`) is only for the main action, the selection, what waits for the user, a value changed but not saved, and the focus ring. Links, notes, bars, meters and avatars are neutral.
- **Contrast.** A text token passes WCAG AA (4.5:1) on every background it sits on, in both themes; `--faint` is the lightest text that does. Check a new token or pairing with axe in both themes.
- **Inactive** is quieter by a step of ink (`--muted`, `--faint`), never by opacity.
- **Meanings:** `--plus` pluses and passes, `--minus` minuses, flags and warnings, `--red` errors, the company red flag and the red band, `--yellow` the yellow band, `--mark` the marks of the criteria, `--ok` success. `--float` is the one shadow, for menus, popovers and dialogs only.
- **Type:** `--t-meta` labels, dates, counts, tags, chips; `--t-body` text, buttons, rows; `--t-head` headings of sections and the side panel, a dialog title; `--t-title` the page title and the vacancy in the pane. Onboarding's page heading is the one size outside the scale. Weights 400 and 500; 600 only for `b`, `strong` and the logo. No negative letter-spacing.
- **Faces:** `--font-ui` for all text, dates included; `--font-num` for what the system measured or what is typed as is (scores, counts, keys, paths, code). Numbers in tables use `tabular-nums` and stand right-aligned.
- **Shape.** Spacing keeps to a 4px grid (the steps 6, 10 and 14 stay). `--r-s` marks, tags, chips; `--r-m` controls; `--r-l` surfaces. Line icons have stroke 1.5. Every transition uses `--ease`.
- **States.** A selected item is a tint or a hairline tile, never a bar on one side. A status is a quiet tag: no dot, no fill. A value changed but not saved carries a violet bar and a word, a removed one is struck through with Undo. Everything pressed is at least 32px high, 40px under 900px. No focus outline is removed without a ring in its place.
- **Avatars** are grey and the same for every company; a company's logo, where there is one, stands instead on a white plate.

## Widgets

A widget is a component in its own folder with a `*.spec.ts` that covers each of its states. It has no HTTP, no router and no knowledge of the page: pages load data, keep state and compose widgets, and have no markup of their own for anything a widget covers. A widget a second screen needs moves to `ui/src/app/shared/`; it is never copied. What links to routes lives in `ui/src/app/shell/`.

Before writing a new one, take the shared one that does the job:

| Need | Widget |
|---|---|
| any hint or tooltip | `appTip` |
| the sheet; a list and a pane in it | `app-sheet` |
| folded rest of a long text | `app-more` |
| a problem with its fix, a failed read with Retry | `app-load-problem` |
| an empty list | `app-empty-state` |
| a question before what cannot be taken back | `app-confirm` (through `Confirmation`) |
| a draft of a page; a save refused as stale | `app-save-bar`; `app-save-conflict` |
| a line edited in place; a pencil or a bin alone | `app-edit-line`; `app-icon-button` |
| a day typed by the user | `app-day-field` |
| a table, rows one Tab stop | `app-data-table`, with `app-pager` under it |
| segments with counts, filters and search above a list | `app-toolbar` |
| navigation of a screen, side cards, the stage hint | `app-screen-nav`, `app-side-panel`, `app-side-card`, `app-stage-hint` |
| a list of runs by day; a history of events | `app-run-list`; `app-timeline` |
| label and value; a strip of facts | `app-kv`; `app-fact-grid` |
| a state as an icon; as a tag | `app-status-icon`; `app-pill` |
| a rule as a chip; a set of chips to choose | `app-chip`; `app-chip-picker` |
| a vacancy in a cell | `app-who`, `app-company-avatar`, `app-site-badge`, `app-place` |
| a score and its breakdown; why a band | `app-score`; `app-rating-why` |
| a vacancy text with marked quotes; a quote | `app-vacancy-text`; `app-quote` |
| a company brief; a company red flag | `app-company-card`; `app-red-flag` |
| a reason to reject | `app-reason-picker` |
| similar postings; two texts side by side | `app-related-menu`; `app-compare` |
| picking or adding a place | `app-place-dialog` |
| bars of one scale; requests against a budget | `app-bar-list`; `app-usage` |
| paths of files | `app-files` |
| the key strip | `app-key-hints` |

The helpers lie next to them: `keys.ts`, `focus.ts`, `writes.ts`, `follow-up-clicks.ts`, `next-change.ts`, `text-lines.ts`, `status-words.ts`, `mark-words.ts`, `file-size.ts`. Each says in its Javadoc what it is for.

## Behaviour

- **Lists.** A list is one Tab stop: the arrows, Home and End move the current row, and nothing inside a row takes Tab. A click anywhere on a row selects it and shows it in the pane. Nothing in a row links away: only Open, `o` or Enter opens the vacancy.
- **Keys.** `j` / `k` move, `o` opens, `s` shortlists, `x` opens the reasons, `w` watches, `u` undoes, `r` opens similar postings, `?` toggles the key strip, `Esc` closes what is open. Keys are ignored inside fields, menus and dialogs and with modifiers. A button names its key only when the key does the same.
- **The address keeps the state:** the list, the segment, the search, the page (from 1), the current row and the open tab are in the query, so a reload and Back show the same screen. A page past the last one turns into the last page with rows. "‹ Back" reopens a list as it was left.
- **Decisions.** A decided row stays in place, dimmed, with its outcome as text and Undo, until the list is left; the cursor moves on. Undo is per row and, with `u`, the last decision of the list.
- **Asking first.** What cannot be taken back asks, says what will happen, and its button names the action ("Mark rejected"). What can be taken back asks nothing. A start that sends requests to sites says how many at most.
- **Saving.** A page that saves as a whole keeps a draft and shows the save bar only while the draft differs; leaving it asks "Discard N unsaved changes?", closing the tab gets the browser's leave warning. After Save the focus goes to the line that says it, after Discard to the title of the part. A value saved at once (a pick, a switch) is undone by one more pick.
- **Refusals.** A 400 shows the server's sentence at its field or in its form, which keeps what was typed. A 409 keeps the draft and shows the server's sentence with "Reload and keep my changes", which puts the unsaved changes on top of the stored version. A refusal is never shown before the server answers.
- **A repeated press** sends nothing: not the second click of a double click, not a held key, not a press while the request runs. Every control that writes uses `Writes` and `appWrite`, and a screen that redraws at once uses `FollowUpClicks`. All decisions on one vacancy are one target, on every screen, the question before a write included. A busy control is `aria-disabled`, never `disabled`, which would drop the focus; one inactive for its own reason (an invalid form, nothing changed) is `disabled`.
- **Optimistic or not.** Decisions in a list change at once and roll back with a notice when the request fails. Forms that write records wait for the server.
- **A failed read** is one problem row with Retry; the blocks that depend on it are left out, not shown empty.
- **Focus.** A dialog or menu returns the focus where it was when it closes. An inactive button that waits for something stays in the Tab order (`aria-disabled`) with its reason as its bubble.
- **Motion** only where something runs (a stage at work, a progress ring, a row expanding, a page of Onboarding changing); all of it stops under `prefers-reduced-motion`.

## Nothing about one user in the code

The interface renders what the server gives and has no fallback texts for it: the rules of the criteria and their weights, the reject reasons, the sources with their names, letters and colours, file paths, the zone that says what "today" is. The screen counts nothing itself: a value the view needs and the answer lacks is a gap of the API, not something to derive. Stage names and statuses are the same for everyone and belong to the interface.

## Done

A UI change is done when, on top of its own criteria, the empty state, a loading error, a 409 conflict (where the screen saves), the 390px width and the dark theme are each covered by a test or a screenshot, and axe passes (`expectAccessible` in `ui/e2e/fixtures.ts`, both themes and a phone).
