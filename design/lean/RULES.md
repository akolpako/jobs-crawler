# House rules of the lean mockups

Decisions of the owner for the reworked mockups in `design/lean/`. They apply to every page. Where
they differ from `design/README.md`, they win, and the difference is listed at the end so the README can be
updated with the product change.

## Rules for every page

1. One fact, one place per screen. A count or status shown on a tile, row or badge is not repeated as text
   beside it; the detail goes into the bubble.
2. No captions or fact lines under the pipeline stage tiles. Details: the bubble of the tile and the stage's
   own screen.
3. A heading has no explanatory sub-line. "How it works" text is one collapsed hint per screen; the key strip
   sits behind "Keys ?".
4. A problem is one sentence (what stopped and why) plus one button named after the fix:
   "Evaluation stopped: Anthropic rejected the API key." [Replace key]. No "go to X" in the sentence when the
   button goes there. An error code stands in brackets at the end, never first.
5. Defaults and zeros are not printed ("ok", "any time", "not recorded", "0 closed"). A row speaks only when it
   differs: a healthy source shows its check mark and numbers, a blocked one "blocked on page 2 · next after
   12:00".
6. A chip names what was found in the vacancy ("Senior with ownership", "Java, Spring"), up to three words;
   the rule's name and full text are in the bubble. The same on every screen (Review, Evaluate, Vacancy).
7. Long generated text (company brief, recommendation, proposal, check list) is one sentence, up to three
   facts and a collapsed "More…" that holds only what the sentence and facts do not say. Passed checks
   collapse into a count.
8. A tooltip is the bubble: it opens on hover, on keyboard focus and on tap, and stays 8px inside the window.
   No native `title` as the only carrier of a fact.
9. One date format: "11 Nov", "Nov 2026", "yesterday 15:58". A period ("today", "last 30 days", "all time")
   stands once, in the heading of its block.
10. Text sizes only from the scale of the README (12 / 14 / 20, and 16 for a section heading or a dialog title), charts included; a chart is drawn one to one,
    never scaled down.
11. Phone (under 900px, touch): everything that waits for the user is visible without sideways scrolling;
    buttons, segments and icon buttons are 40–44px tall; no key letters in buttons. Desktop does not change.
12. Budget: about 280 visible words on a stage screen at 1440 with the pane open (Review is 273, Digest 126).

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

## Digest

- Sub-line: "Last collected today 06:00" only.
- "Needs attention": a list of short rows, one sentence and one action each, in this order: a failure of the
  built-in evaluation, a blocked source, skipped vacancies ("2 vacancies were skipped by the built-in evaluation."), the
  queue ("2 vacancies wait for evaluation."). Up to four rows.
- Funnel: all time, compact grey flow in the middle column, one accent for "waiting", widths not to scale.
- "Sources today": rule 5.
- Phone: the five stages in one row of small tiles, no sideways scroll.
- Layout: never more than three boxes in a row, however wide the window: "Needs attention", "Funnel",
  "Why you reject"; "Sources today" opens the second row on the left, one column wide. A row is as tall as
  its tallest box, so a rule of the second row never cuts through a box of the first.
- Funnel branch words: pending / filtered / merged / to evaluate / new / watched / rejected / to apply / closed.
  One vacancy, one branch: a watched one is its own branch of Rated, one the employer closed its own branch of
  the step it reached.

## Review pane

- Order: actions → "Why Yellow · 64" with the chips and the red flag → facts strip → Company → vacancy text.
- The score stands in the heading; no equation line. The weighted breakdown is in the bubble of the score.
- The pane head carries the company only; the city is in the facts strip.
- The red-flag card has no "Red flag." prefix; the bubble of its chip carries the fact, not the rule text.

## Every other page

- The reworked Digest and Review in `design/lean/` are the reference: a pattern solved there
  (collapsed hint, "Keys ?", chips with a bubble, the company brief, a problem row with its button, the
  bubble itself) is reused as it is, not solved again in another way.
- A pane that shows a rated vacancy (Evaluate → Rated, the Vacancy page) is the Review pane.
- Numbers are the same on every page: Found 452, Fully loaded 166, Rated 15, 2 to evaluate (both skipped),
  5 new in Review, 2 to apply. Applied lists 8 applications, 2 of them from the pipeline (the funnel's 2).
- A page without stage counters has no metric strip: the segments of the list carry the counts.
- A section with nothing in it is left out, not printed empty ("not recorded", "no link", "—").
- Unsaved changes: a save bar ("1 unsaved change", Discard, Save) that shows only while the draft differs.
- Settings on a phone: one select with all parts, plus buttons for the parts where something waits.
- Onboarding: one sentence under the heading of a step, the rest behind "More"; what Skip leaves is the
  bubble of Skip.
- A missing or unreadable CV in Prepare is one problem row with its button above the list.
- Recommendations are one pill and one sentence, quotes behind "More": the first sentence of an advice must
  stand alone (a requirement on the prompt).
- Collapsed hint: "Your turn" on Review and Prepare, "How it works" on Evaluate and Settings; none where there
  is nothing to explain. It opens upwards, so its button does not move.
- A list is one Tab stop with arrow keys inside; nothing inside a row takes Tab; a closed row is out of the
  Tab order. The text of a bubble is the description of its element for a screen reader.
- Phone: the pane opens inline under the tapped row on every stage page; lists of a stage are Review's chips
  with the overflow menu and full names; what only opens a bubble has a 40px touch area.
- Meaning never by colour alone (a dot marks "required" and a high priority).
- Mock data: today is 10 Dec 2026, one CV owner, one vacancy in one state on all pages.

## Differences from design/README.md

- Digest sub-line (README: open vacancies; the last collection under the Collect tile).
- Funnel of all time (README: funnel of the week) and its shape.
- No captions under stage tiles.
- Status of a healthy source without text (README: icon plus text).
- Score in the heading instead of "score and its breakdown above the chips".
- Bubble instead of `title` for Score, Site badge, Status icon, row counts.
- Touch sizes under 900px (README: 28px buttons).
- Digest on a phone: stages in one row (README: large tiles).
- Applied without the metric strip; "Sent" is "Applied".
- Settings: save bar for Schedule and AI, select on a phone, limits line without values, shape of a
  proposal card, tier rows without description, no "not set" tag.
- Prepare: one problem row for a missing CV instead of the violet "Add CV"; side panel without group labels.
- Evaluate: no separate Skipped list; the list is one Tab stop.
- Pipeline sheet drawn by the shared strip and tiles, without captions.
