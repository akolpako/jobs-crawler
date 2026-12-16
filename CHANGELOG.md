# Changelog

What changed for someone who runs jobs-crawler, newest first. A version is a tag `vX.Y.Z` on `main`; `main` between two tags holds work that is not released yet. Install and update to the newest tag (see "Install" and "Update" in the [README](README.md)).

Each version says what an update asks of you under **Updating**: nothing, most of the time. The server brings the database forward on start, and an older server does not start on a newer database, so take a backup first (`scripts/backup.sh`): there is no way back but the backup. While no version is set yet, Unreleased describes the whole program: a change edits the line it touches or adds one next to it.

## Unreleased

The first version. What the program does:

- Collects vacancies from jobs.ch, LinkedIn, SwissDevJobs and Tecnoempleo. Every site is off until you switch it on in Settings → Sources, with its own keywords, locations and limits. Switzerland and Spain have a preset; several countries can be chosen in the onboarding, which asks for the settings, sources and criteria on the first start.
- While a collection runs, the new vacancies of the start shown on Collect → Runs update in place: the block stays between two reads and when a read fails.
- The clock icon of whatever is still going turns: a start and its sources on Collect → Runs, an evaluation run, the reading of your CV, the download of towns. It stands still if your system asks for reduced motion.
- Collect → Runs shows what a source is doing: press its name and a window lists the requests of that run, newest first, with what was asked, when, and how the site answered. While the run goes, the line on top says what it waits for, why and for how long. A run from before the requests were recorded says so.
- Filters the vacancies by title words and hard rules, rates the rest by the weighted pluses and minuses of your criteria and sorts them into bands. The agent that evaluates connects over MCP (`/jobs` skill for Claude Code in `claude/`); the server can also evaluate on your own Anthropic key (Settings → AI), started by the button only.
- A model that fills an optional part of its answer with blank strings, such as the rejection next to a rating, is read as if it left the part out: the vacancy keeps its rating. A rejection filled only in part is refused, and the model is told how to correct it.
- A vacancy the built-in evaluation got no usable answer for is skipped by new runs for up to 7 days. Every view of Evaluate says above its list how many are skipped; To evaluate says why, shows the reason of each and lets the next run take them again.
- Web UI on <http://localhost:8731>, in English, Russian or German: Digest, Collect, Evaluate, Review (shortlist, reject, watch list, duplicates), Prepare (your CV: what an applicant tracking system reads, recommendations for it), Applied, Companies with briefs and logos, and Settings (places, schedule, export and import).
- The stages of the top strip open no bubble. What is wrong behind the `!` of Collect or Evaluate is said above the lists of that screen, with the button of the fix; the tiles of Digest keep their bubbles.
- A job site of a country that is not among your places has no card in Settings → Sources and is not in the source filter of Collect → Raw, unless it is switched on: Tecnoempleo shows once Spain is added in Settings → Places.
- On Collect → Runs the source list, "Dry run" and "Collect now" stay in one row at every window width: the source list gives way, and in a narrow pane the other two get smaller.
- The source list of that row offers only the sources that are switched on. A source switched off since the screen was opened gets no request.
- A source skipped because of its minimum interval or its cooldown after blocks can be collected anyway: the message after a start on Collect → Runs says in the language of the interface why it was skipped and from when it can start, with the button "Start anyway". "Start anyway" in the question before a start now starts the paused sources too, and is offered only where something would start. For the API it is `force` of `POST /api/runs`; it keeps the daily budget and resets nothing. The run says why it was skipped (`pause`), and its error names the source and the interval, not a setting.
- `runs_last` of the MCP tools says with which HTTP status a site refused a run and lists no requests of a run any more; `GET /api/runs/{id}/requests` gives them by pages. The `/jobs` skill needs no new copy for it.
- A collection records every request it sends to any of the four sites, repeats included, and writes it while it runs: `GET /api/runs/{id}/requests` shows what was asked, what the site answered, how many cards a page had, and the next attempt with its reason and time while the source waits. Runs of jobs.ch, SwissDevJobs and Tecnoempleo from before this have no such list. A collection that another instance of the server has closed sends no further request.
- The key of the AI provider is stored in the database encrypted, so a program that reads MongoDB, or a copy of the database, does not get it. The server creates the master key itself, in a file outside the database; it does not protect from someone who reads both. If the file is lost, the server starts and asks for the key again: [docs/configuration.md](docs/configuration.md#master-key).
- Backup and restore of the database with `scripts/backup.sh` and `scripts/restore.sh`; the export of the configuration as a preset.

### Updating

- A new installation: nothing to do.
- If you have run `main` so far: take a backup (`scripts/backup.sh <folder>`); once the version is tagged, run `git fetch --tags`, `git checkout "$(git tag --sort=-v:refname | head -n 1)"` and `docker compose up -d --build`. Your clone then sits on the tag; the same checkout takes you to every later version. If your clone is on a commit of `main` newer than the tag, stay on it until the next version: the database may be ahead of the server of the tag, and that server does not start.
- The key of the AI provider: nothing to do, the first start encrypts the one you saved. The plain key can survive in older copies of the database and in files MongoDB has not overwritten yet: if you made a `mongodump` by hand or copied the volume `mongo-data`, create a new key at the provider, delete the old one there and enter the new one in Settings → AI. `scripts/backup.sh` never held the key. If you set the log of the MongoDB driver (`org.mongodb.driver`) to `DEBUG`, switch it off before this start: it would print the old key once.
- A copy of the skill (not a symlink) has to be made again, as in the README.
- Vacancies the built-in evaluation passed over because the rejection of the answer was blank stay passed over for a week: press "Evaluate again" on them under Evaluate, "To evaluate", then run Evaluate. This fix alone asks for no new copy of the skill: the server hands the guides to the agent.
