# House rules

Decisions of the owner for the look, the words and the behaviour of every screen. Read this file whole before any
change of the interface. How a screen looks and behaves now is in its code, its tests and on the test stand; these
rules say how any next screen or change is made. Where a screen differs from them, the rules win.

## Rules for every page

1. One fact, one place per screen. A count or status shown on a tile, row or badge is not repeated as text
   beside it; the detail goes into the bubble.
2. No captions or fact lines under the pipeline stage tiles. Details: the bubble of the tile and the stage's
   own screen.
3. A heading has no explanatory sub-line. "How it works" text is one collapsed hint per screen; the key strip
   sits behind "Keys ?". A sentence that explains how the system works goes into the empty state of its list or
   the bubble of the element it explains. A list title has a line under it only when that line is the state or
   the bounds of the list ("Taken down in the last 30 days while it waited here.").
4. A problem is one sentence (what stopped and why) plus one button named after the fix:
   "Evaluation stopped: Anthropic rejected the API key." [Replace key]. No "go to X" in the sentence when the
   button goes there. An error code stands in brackets at the end, never first.
5. Defaults and zeros are not printed ("ok", "any time", "not recorded", "0 closed"). A row speaks only when it
   differs: a healthy source shows its check mark and numbers, a blocked one "blocked on page 2 · next after
   12:00". A section with nothing in it is left out, not printed empty ("not recorded", "no link", "—").
6. A chip names what was found in the vacancy ("Senior with ownership", "Java, Spring"), up to three words;
   the rule's name and full text are in the bubble. The same on every screen. Where the API gives no phrase
   of what was found, the chip is the short name of the user's own rule (its label, or its text up to the
   colon) and never says more than the rule.
7. Long generated text (company brief, recommendation, proposal, check list) is one sentence, up to three
   facts and a collapsed "More…" that holds only what the sentence and facts do not say. Passed checks
   collapse into a count.
8. A tooltip is the bubble: it opens on hover, on keyboard focus and on tap, and stays 8px inside the window.
   No native `title` as the only carrier of a fact.
9. One date format: "11 Nov", "Nov 2026", "yesterday 15:58", with the year only when it is not this one. A
   period ("today", "last 30 days", "all time") stands once, in the heading of its block.
10. Text sizes only from the type scale below (12 / 14 / 20, and 16 for a section heading or a dialog title),
    charts included; a chart is drawn one to one, never scaled down.
11. Phone (under 900px, touch): everything that waits for the user is visible without sideways scrolling;
    buttons, segments and icon buttons are 40–44px tall; no key letters in buttons. Desktop does not change.
12. Budget: about 280 visible words on a stage screen at 1440 with the pane open.
13. A pattern solved once (collapsed hint, "Keys ?", chips with a bubble, the company brief, a problem row with
    its button, the bubble itself) is reused as it is, not solved again in another way. A pane that shows a
    rated vacancy is the Review pane: actions, "Why <band>" with the score in the heading and the breakdown in
    its bubble, the chips and the red flag, the facts, the company, the text.
14. Meaning never by colour alone: an icon, a glyph, a word or a dot carries it too (a dot marks "required" and
    a high priority; an unrecognised place is italic and dotted as well as faint).
15. Counts from a thousand are written short ("15.6k"); a count over 99 in a mark reads `99+`. The exact
    number is in the bubble.

## Glossary

| Thing | Word |
|---|---|
| Claude Code run by `/jobs` | agent |
| The server evaluating with the API key | built-in evaluation |
| Vacancies not yet evaluated | "wait for evaluation", in the funnel "to evaluate" (neutral: true for both) |
| A vacancy whose text is loaded | Fully loaded (was "With text") |
| A vacancy whose text is not loaded | Not loaded yet (was "Waiting for text", "Without text") |
| Dropped by a title rule or by a hard rule | filtered (the bubble says which) |
| Funnel legend | waiting / out |
| Review counter | "5 left" (stays) |
| The day an application went out, its column and status | Applied (was "Sent") |
| Evaluate lists | Filtered / To evaluate / Rated; "Skipped" is a mark inside To evaluate, with "Evaluate again" |
| Who rated | "By: Agent" / "By: Built-in evaluation" |
| A source that had no run | Did not run |
| Title-filter lists (Settings, Onboarding) | Pass words / Fail words |
| The collapsed rest of a long text | More |
| The collapsed hint of a Settings part | How it works |
| CV words against a vacancy | In your CV / Not in your CV |
| Checks with nothing to report | "N checks passed" (collapsed) |
| After an outcome in Prepare | "Applied today." + Show in Applied; "Rejected: <reason>." + Show in Rejected |
| A failed upload | "Not added: …" / "Not replaced: …" + Choose another file |
| Proposal card facts | Evidence / Accept saves / Evaluated again / Rejected before |
| No reply to an application | No answer (pill, "Mark no answer", closed row) |
| A new entry of an application | Add event (button, form heading, submit); "Add note" on a final status |
| Unclear marks of a hard rule | column "Unclear when"; bubble "Unclear: …" |
| The system found two postings not to be duplicates | Different (the user's own decision is "Not a duplicate") |
| A place the server does not know | italic, dotted, bubble "Place not recognised yet"; in Settings "no place set" |
| Start of the built-in evaluation (play button) | Start the built-in evaluation |
| A blocked source | "LinkedIn stopped: the site blocked the search (code 999)."; "blocked on page 2 · retry after 12:00" |
| Run pills | Limit / Stopped |
| Funnel columns | Found / Fully loaded / Rated / Shortlisted / Applied (states, not stage names) |

Russian and German name these things one way each, on every screen and in Onboarding:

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

- The app is a strip of the five stages on top (50px; every screen but Digest, whose large flow does the same
  job), a rail of icons on the left (64px; a violet count on an icon says how much waits there) and the sheet.
  A stage screen splits the sheet into a side panel (272px: the screen's navigation and small cards), a list
  (430px) and a reading pane (the rest). A screen with one table and no navigation has no side panel; a screen
  that is one column (a table, a form) is the sheet alone.
- From 1180px the sheet is no card: rail, side panel, list and pane are regions of one surface, each a step
  lighter than the one before, parted by 1px `--line` hairlines with no margin, corner or shadow. Under 1180px
  the sheet is a card on the app background: 8px margin, a 1px `--line` border, radius `--r-l`, no shadow.
- No frame in a frame: a list is ruled rows from edge to edge of its column, facts are a strip between two
  hairlines, a block is a section under a hairline, a brief is plain text. Only a card that stands for one thing
  (a source, a rule group, a proposal) keeps a frame. A form page that is read line by line is at most 760–820px
  wide: a frame is no wider than what is in it.
- The error of a failed start (Play of a stage, a fix button of a problem row) has a row of its own under the
  strip, as wide as the screen: it wraps, breaks a long word, and covers no stage and no button at any width. On
  Digest it stands under the flow. Only the last error is shown.
- List and pane scroll separately; the sheet is as tall as the window; rail and side panel are sticky.
- A row of a vacancy list shows the role in up to two lines and then an ellipsis, the whole role in its bubble
  while it is cut and in the pane; company and place follow in one line, the company cut first, a date never.
- Until the reads a screen needs have answered (or failed), it shows its title and one loading line; then its
  blocks come together. Nothing on a page moves once it is drawn: not when data arrives, not when a choice is
  made (a chosen chip or tile changes its colour, not its box), not when a hint opens (a hint at the bottom of
  a column opens upwards).
- Key hints are a strip at the bottom of the sheet, from 1180px and with a mouse only, folded by default behind
  "Keys ?". It names only the keys that do something now.
- Every screen has one `h1` and skips no heading level; where the visible title goes (a side panel turned into
  a row of tabs on a phone) it stays for a screen reader. The first Tab stop is "Skip to content".
- Something stuck to the bottom of the window (a save bar on a phone, a foot bar) keeps its room: the scroller
  has a `scroll-padding-bottom` of its height, so a control reached by Tab is never under it.

## Widths

| Width | Change |
|---|---|
| from 1180px | the full layout; the key strip exists (with a mouse) |
| under 1180px | the reading pane goes under the list (a pane with nothing in it is not drawn); side lists may become one row of tabs above the sheet with an "Other ▾" menu for the rest |
| under 900px | one column: the rail becomes a top row of icons, the side panel a row of tabs or tiles with one "Other" menu, its cards hidden; the pane opens inline under the tapped row and drops what the row already says; controls 40px tall; no key letters; a key letter in a button only from 900px with a mouse |
| under 600px | pairs and side-by-side fields stack; a `wide` table column is left out and another cell carries its words |

At 390px nothing scrolls sideways but a table that is its own scrolling region. A row of tabs that does not fit
shows each tab as its letter or icon and count, only the selected one with its name, cut with an ellipsis.

## Tokens and type

- Every colour, size, radius and curve is a token of `:root` in `ui/src/styles.css`, which is also the Tailwind
  theme (`bg-panel`, `text-muted`, `border-line`). Use the token, never a literal value. Light and dark follow
  the system: each colour is one `light-dark(<light>, <dark>)` value, with no second block for the dark theme.
- A text token passes WCAG AA (4.5:1) on every background it sits on, in both themes; `--faint` is the lightest
  text that does. A new token or pairing is checked with axe in both themes before it is used. Something
  switched off or inactive is quieter by a step of ink (`--muted`, `--faint`, an inactive button `--panel-2` with
  `--faint` text and a `--line-strong` border), never by opacity.
- Roles: `--bg` app and side panel; `--rail` a step darker; `--panel`, `--panel-2` sheet, cards, menus and the
  quieter surface inside them; `--line`, `--line-strong` hairlines and the edges of buttons, tags and the top of a
  list; `--field-line` the edge of a field one types into (3:1 on every surface); `--text`, `--muted`, `--faint`
  text, secondary text, labels; `--plus` pluses and passes, `--minus` minuses, flags and warnings, `--red`
  company red flag, errors and the red band, `--yellow` the yellow band, `--mark` the marks of the criteria,
  `--ok` success; `--float` the one shadow, for menus, popovers and dialogs only.
- Violet (`--accent*`, `--btn`) is only for the main action, the selection, what waits for the user and the focus
  ring. Links, notes, bars, meters and avatars are neutral; a link is text with a `--line-strong` underline that
  turns violet on hover.
- Type: `--t-meta` 12px (labels, dates, counts, tags, chips, key hints, secondary lines), `--t-body` 14px (text,
  buttons, rows, facts; line height 1.5), `--t-head` 16px (headings of the side panel and of sections, a dialog
  title), `--t-title` 20px (page title, the vacancy in the pane). Weights 400 and 500 (headings, the role or name
  of a row, buttons, tags, the selected tab, values); 600 only for `b`, `strong` and the logo. No negative
  letter-spacing. Onboarding's page heading (28px, 24px under 640px) is the one size outside the scale.
- Faces: `--font-ui` for all text, dates included; `--font-num` for what the system measured or what is typed as
  is (the score, counts, marks, keys, paths, code). Numbers use `tabular-nums` and stand right-aligned in tables.
- Spacing keeps to a 4px grid (the steps 6, 10 and 14 stay). Every transition uses `--ease`. Line icons are
  stroke 1.5, 16px inside buttons, tabs and search fields.
- Radius: `--r-s` 4px marks, tags, chips, counts, keys; `--r-m` 6px controls; `--r-l` 10px surfaces (cards, menus,
  dialogs, tiles). Round things stay round.
- Focus ring: 2px `--accent`; on a field it stands in place of the edge, never a change of the edge's colour
  alone. No focus outline is removed without this replacement.
- A selected item is a tint (`--accent-soft`) or a hairline tile (`inset 0 0 0 1px --line-strong` on `--panel`),
  never a bar on one side. A status is a quiet tag: its label in a 1px border, radius `--r-s`, 12px at 500, no
  dot and no fill; each tone is its colour mixed 45% into the border and the text in its colour. Avatars are grey
  and the same for every company (letters in `--muted` on `--panel-2`); a company's logo, where there is one,
  stands instead on a white plate. A value the user changed but did not save carries a violet bar and a word, a
  removed one is struck through with Undo.
- Pressed (`:active`): a button `--nav-active`, the primary `--accent-strong`. Everything pressed is at least
  32px high, 40px under 900px; what only opens a bubble has a 40px touch area on a phone.

## Widgets

- Every widget is a standalone Angular component with signal inputs and outputs, in its own folder with a
  `*.spec.ts` that covers each of its states. It has no HTTP, no router and no knowledge of the page: pages load
  data, keep state and compose widgets, and have no markup of their own for anything a widget covers. A widget
  a second screen needs moves to `ui/src/app/shared/`; it is never copied. What links to routes lives in
  `ui/src/app/shell/`.
- Before writing a new one, take the shared one that does the job:

| Need | Widget |
|---|---|
| any hint or tooltip | `appTip` (`tipReach` makes a plain element a Tab stop, `tipCut` shows the bubble only while the text is cut, `tipSilent` keeps it for a screen reader only) |
| folded rest of a long text | `app-more` |
| a problem with its fix, a failed read with Retry | `app-load-problem` |
| an empty list | `app-empty-state` |
| a question before what cannot be taken back | `app-confirm` (through `Confirmation`) |
| a draft of a page; a save refused as stale | `app-save-bar`; `app-save-conflict` |
| a line edited in place | `app-edit-line` |
| a pencil or a bin alone | `app-icon-button` |
| a day typed by the user | `app-day-field` |
| a table, rows one Tab stop | `app-data-table`, with `app-pager` under it |
| segments with counts, filters and search above a list | `app-toolbar` |
| navigation of a screen, side cards, the stage hint | `app-screen-nav`, `app-side-panel`, `app-side-card`, `app-stage-hint` |
| a list of runs by day | `app-run-list` |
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
| a history of events | `app-timeline` |
| paths of files | `app-files` |
| the key strip | `app-key-hints` |

- Shared helpers next to them: `keys.ts` (`ignoredKey`: a key typed in a field, with a modifier or in an open question is not the screen's), `focus.ts` (moves the focus to what the next render shows), `writes.ts` (a write control against a repeated press: `Writes`, `appWrite`, `heldKey`), `follow-up-clicks.ts` (`FollowUpClicks`: the rest of a double press that started a write), `next-change.ts` (`injectNextChange`: a write stays busy until the screen has read what it changed), `text-lines.ts`
  (lines that start with `- ` are a list), `status-words.ts` and `mark-words.ts` (the words of statuses and
  marks), `file-size.ts`, the folded state of hints in `help/`.

## Behaviour

- **Lists.** A list is one Tab stop: the arrows, Home and End move the current row, nothing inside a row takes
  Tab, a closed row is out of the Tab order. One row is current; a click anywhere on it selects it and shows it
  in the pane. Nothing in a row links away: only Open, `o` or Enter opens the vacancy.
- **Keys.** `j` / `k` move, `o` opens, `s` shortlists, `x` opens the reasons, `w` watches, `u` undoes, `r` opens
  similar postings, `?` toggles the key strip, `Esc` closes what is open. Keys are ignored inside fields, menus
  and dialogs and with modifiers. A button names its key only when the key does the same.
- **The address keeps the state.** The list, the segment, the search, the page (from 1), the current row and
  the open tab are in the query, so a reload and Back show the same screen. A page past the last one turns into
  the last page with rows. "‹ Back" to a list reopens it with its query as it was left.
- **Decisions.** A decided row stays in place, dimmed, with its outcome as text and Undo, until the list is
  left; the cursor moves on. Undo is per row and, with `u`, the last decision of the list.
- **Asking first.** What cannot be taken back asks with the Question widget, which names what will happen and
  whose button names the action ("Mark rejected"). What can be taken back (a merge undone by Split) asks
  nothing. A start that sends requests to sites says how many at most.
- **Saving.** A page that saves as a whole keeps a draft and shows the save bar only while the draft differs.
  Leaving it with a draft asks "Discard N unsaved changes?"; closing the tab gets the browser's leave warning.
  After Save the focus goes to the line that says it; after Discard to the title of the part. A value saved at
  once (a pick, a switch) is undone by one more pick and is inactive while its request runs.
- **Refusals.** A 400 shows the server's sentence at its field or in its form, which keeps what was typed. A 409
  keeps the draft as typed and shows the server's sentence with "Reload and keep my changes"; that reads the
  stored version and puts the unsaved changes on top. A refusal is never shown before the server answers.
- **A repeated press.** A button that sends a request is inactive for its own target while the request runs:
  `aria-disabled`, `aria-busy`, focus kept, no change of label. The second click of a double click and a held key
  send nothing. All decisions on one vacancy are one target, on every screen, and a question before a write is
  part of it, so a second press opens no second question. The second click or tap of a double press that started
  a write does nothing, whatever the redraw put under the pointer (`FollowUpClicks`). A click of the keyboard (Enter, Space) is no press of that kind: it neither starts the guard nor is held by it. A control inactive for its own reason (an invalid form, nothing changed) stays `disabled`; one that is only busy is never `disabled`, which would drop the focus.
- **Optimistic or not.** Decisions in a list (counters, ring, pane) change at once and roll back with a notice
  when the request fails. Forms that write records wait for the server.
- **A failed read** is one problem row with Retry; the blocks that depend on it are left out, not shown empty.
- **Focus.** A dialog or menu returns the focus where it was when it closes. A bubble's text is the description
  of its element for a screen reader. An inactive button that waits for something stays in the Tab order
  (`aria-disabled`) with its reason as its bubble.
- **Motion** only where something runs (a stage at work, a progress ring, a row expanding, a page of Onboarding
  changing); all of it stops under `prefers-reduced-motion`.

## Nothing about one user in the code

The interface renders what the server gives and has no fallback texts for it. These differ between users and
come from the database: the weights and texts of pluses, minuses and hard rules; the rule under a band (built by
the server); the reject reasons; the sources, their names, letters and colours (declared by the adapter); file
paths; the zone that says what "today" is. The screen counts nothing itself: segments, counts, quiet days,
follow-ups and limits come from the server; a value the view needs and the answer lacks is a gap of the API, not
something to derive. Stage names, statuses and the marks of the strip are the same for everyone and belong to
the interface.

## Tests

- Every widget has a component test from its inputs to each rendered state. In Angular tests answer an API
  error with `flushProblem`.
- A UI change is done when, on top of its own criteria, the empty state, a loading error, a 409 conflict (where
  the screen saves), the 390px width and the dark theme are each covered by a test or a screenshot, and axe
  passes (`expectAccessible` in `ui/e2e/fixtures.ts`, both themes and a phone).
- Playwright screenshots and ARIA snapshots (`expectStructure`) cover the narrow layout and both themes.
- Test data has made-up companies, people and texts.
