# Interface rules

Decisions of the owner for every screen. Read them before any change of the interface. Where a screen differs, the rules win. Components, catalogs and lint: [ui/CLAUDE.md](../ui/CLAUDE.md). Tests: [testing.md](testing.md).

## Every page

1. **One fact, one place per screen.** A count or status shown on a tile, row or badge is not repeated as text beside it; the detail goes into the bubble. No captions under the stage tiles.
2. **No explanations on the page.** A heading has no sub-line. "How it works" is one collapsed hint per screen; the rest goes into an empty state or a bubble. One exception: before personal data (the name, the text of the CV) is sent, plain visible text names who gets it, at each action that sends it, not only a tooltip.
3. **A problem is one sentence and one button** named after the fix: "Evaluation stopped: Anthropic rejected the API key." [Replace key]. An error code stands in brackets at the end.
4. **Defaults, zeros and empty sections are not printed** ("ok", "any time", "0 closed", "not recorded", "—"). A row speaks only when it differs. One exception: a band of Review with nothing left shows a quiet 0.
5. **A chip names what was found in the vacancy** ("Senior with ownership"), up to three words; the rule's name and text are in the bubble. Without such a phrase it is the short name of the user's own rule, and never says more than the rule.
6. **Long generated text** is one sentence, up to three facts and a collapsed "More…" that repeats neither. Passed checks collapse into a count.
7. **Dates and numbers:** "11 Nov", "Nov 2026", "yesterday 15:58", with the year only when it is not this one; "15.6k", `99+`, with the exact number in the bubble; in the top strip, which has no bubble, the exact one is on the screen of the stage and in the words a screen reader hears. A period stands once, in the heading of its block.
8. **Meaning never by colour alone:** an icon, a word or a dot carries it too. A native `title` is never the only carrier of a fact.
9. **Budget:** about 280 visible words on a stage screen at 1440 with the pane open.
10. **Phone** (under 900px): everything that waits for the user is visible without sideways scrolling, what is pressed is at least 40px tall, no key letters in buttons. At 390px only a table may scroll sideways, in its own region.
11. **A pattern solved once is reused as it is.** A pane that shows a rated vacancy is the Review pane.

## Words

One word per thing, on every screen. Look in the catalogs (`ui/src/app/i18n/`) before you add one. Easy to get wrong:

| Thing | Word |
|---|---|
| Claude Code run by `/jobs` | agent |
| The server evaluating with the API key | built-in evaluation |
| Vacancies not yet evaluated | wait for evaluation |
| A vacancy whose text is loaded / is not | Fully loaded / Not loaded yet |
| Dropped by a title rule or by a hard rule | filtered |
| Title-filter lists | Pass words / Fail words |
| An application that went out | Applied, never "Sent" |
| Two postings that are not duplicates | Different (the system found it) / Not a duplicate (the user decided it) |

| English | Russian | German |
|---|---|---|
| waits for evaluation | ждёт оценки | wartet auf die Bewertung |
| filtered | отсеяна | aussortiert |
| skipped | пропущена | übersprungen |
| let through (by the title filter) | прошла фильтр | durchgelassen |
| CV | CV | Lebenslauf |

## Look

- **Tokens only.** Every colour, size, radius and curve is a token of `:root` in `ui/src/styles.css`, never a literal value.
- **Violet** is only for the main action, the selection, what waits for the user, a value not saved yet, and the focus ring. Links, notes, bars and avatars are neutral.
- **Contrast:** check a new token or pairing with axe in both themes. Inactive is quieter by a step of ink, never by opacity.
- **No frame in a frame.** Regions are parted by hairlines, a list is ruled rows from edge to edge. Only a card that stands for one thing (a source, a rule group, a proposal) keeps a frame. Shadows are for menus, popovers and dialogs.
- **A status is a quiet tag:** no dot, no fill. A selected item is a tint or a hairline tile, never a bar on one side.
- **`--font-num`** is for what the system measured or what is typed as is (scores, counts, keys, paths); all other text, dates included, is `--font-ui`.
- **Nothing moves once it is drawn:** not when data arrives, not on a choice, not when a hint opens. Until its reads have answered, a screen shows its title and one loading line.
- **Motion** only where something runs; all of it stops under `prefers-reduced-motion`.
- **Widths:** the full layout from 1180px; under it the reading pane goes under the list; under 900px one column, and the pane opens under the tapped row; under 600px side-by-side fields stack.

## Widgets

Look in `ui/src/app/shared/` before writing anything: a bubble (`appTip`), a problem with its fix (`app-load-problem`), a question (`app-confirm`), a table, a chip, a tag, a score and some forty more are there. A widget has no HTTP, no router and no knowledge of the page, and a `*.spec.ts` that covers each of its states. One that a second screen needs moves to `shared/`; it is never copied.

## Behaviour

- **Lists.** A list is one Tab stop: the arrows move the current row, a click selects it and shows it in the pane. Nothing in a row links away: only Open, `o` or Enter opens the vacancy.
- **Keys** mean the same on every screen: `j` / `k` move, `o` opens, `s` shortlists, `x` opens the reject reasons, `w` watches, `u` undoes, `r` opens similar postings, `?` shows the keys, `Esc` closes.
- **The address keeps the state** (list, search, page, current row, open tab): a reload and Back show the same screen.
- **Decisions** change at once and roll back with a notice when the request fails. A decided row stays in place, dimmed, with its outcome and Undo, until the list is left. Forms wait for the server.
- **Asking first.** Only what cannot be taken back asks, and the button names the action ("Mark rejected"). A start that sends requests to sites says how many at most.
- **Refusals.** A 400 shows the server's sentence at its field; a 409 shows it with "Reload and keep my changes". What was typed is never lost, and leaving a page with a draft asks.
- **A repeated press sends nothing.** Every control that writes uses `Writes` and `appWrite`; a screen that redraws at once uses `FollowUpClicks`. A busy control is `aria-disabled`, never `disabled`, which would drop the focus.
- **A failed read** is one problem row with Retry; the blocks that depend on it are left out.
- **Focus** goes back where it was when a dialog or menu closes, and never falls to the page's body when a button disappears.
- **Nothing about one user in the code.** Rules, weights, reject reasons, sources, paths and "today" come from the server, and the screen counts nothing itself: a value the answer lacks is a gap of the API.

## Done

A UI change is done when the empty state, a loading error, a 409 (where the screen saves), the 390px width and the dark theme are each covered by a test or a screenshot, and axe passes (`expectAccessible` in `ui/e2e/fixtures.ts`).
