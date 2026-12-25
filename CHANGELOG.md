# Changelog

What changed for someone who runs jobs-crawler, newest first. A version is a tag `vX.Y.Z` on `main`; `main` between two tags holds work that is not released yet. Install and update to the newest tag (see "Install" and "Update" in the [README](README.md)).

Each version says what an update asks of you under **Updating**: nothing, most of the time. The server brings the database forward on start, and an older server does not start on a newer database, so take a backup first (`scripts/backup.sh`): there is no way back but the backup.

## Unreleased

- **Advice on the CV states a more honest time and price, and a long answer is paid once.** The running line says from half a minute to two minutes, and the estimate in the bubble of the button counts the model's thinking, so it is higher than before. The limit of an answer is higher, so a long one is no longer cut and asked again. The server log says when an answer was asked again or sent back for a correction. Nothing to do.
- **A country with words about remote work or several places is accepted as the place of a spelling:** "Suisse (télétravail)", "Switzerland, multiple locations", "Diverse Standorte, Schweiz". The server used to refuse the country your agent or the built-in evaluation answered for them. A spelling that was answered "unsure" for this reason stays so: set its place in Settings → Places, under Unrecognised places.
- **A collection that found only vacancies you already have says so:** "all 307 already known" under the site in Collect → Runs and in the list of runs, where it used to read "0 new" and looked broken.
- **The line above a translated vacancy text says "Machine translation."** It used to say "Translated by the agent." also when the built-in evaluation had made the translation.
- **Russia can be chosen as a country,** with its search words and title words, and its regions and towns are found in Russian as well as in English. Its sites are hh.ru and LinkedIn, which is blocked in Russia and has almost no vacancies for the country.
- **Vacancies of hh.ru can be collected,** for those who chose Russia: in all of the country, in Moscow, in Saint Petersburg or in one of the regions known by name; any other place is refused when you enter it. The key skills and the pay stand in the text of a vacancy, with "before taxes" or "in hand" as the site says it; monthly pay also becomes the salary per year. **The [terms of the site](https://hh.ru/terms) forbid automated collection:** it is off, and whether to switch it on is your decision.
- **Many places are recognised without an AI, right when a vacancy is collected.** A large city, a region and, once the towns of your countries are downloaded, a town whose name is the only one show their place at once, under its name in the directory: "Москва" shows as Moscow. So does a town written with its region, its country or both: "Buchs, Aargau, Switzerland", "Одинцово (Московская область)". Before, every new spelling waited for the evaluation. What could mean several places, or has other words besides the name, still waits for it. [The rules](docs/configuration.md#how-a-spelling-gets-its-place). What you or your agent decided stays as it is. A spelling you removed from its place is now listed in Settings → Places under Unrecognised places, so you can set its place there without an agent; the app also says "the server" where the server marked a spelling or made a place.
- **The AI chooses the place of an unclear spelling from the directory instead of from memory.** Next to a name several places have, such as "Buchs", it now sees up to five of them with region, country and population, and picks by the vacancy, both your agent and the built-in evaluation. A place you have already is reused, also when you moved it elsewhere. A batch with such names is a little larger.
- **A spelling can be given no place,** because it names none ("Nice" cut out of "Nice to have") or because its place does not matter to you. Choose No place where you set the place of a spelling in Settings → Places: it leaves Unrecognised places and the count on the Digest, and its vacancies show what the site wrote, without the "unrecognized" mark. The decision holds for new vacancies too. Settings → Places lists such spellings under No place, where you can set a place or Remote, or take the decision off.
- **Towns of Russia lie in their own regions.** Towns of 15 regions, Saint Petersburg and Nizhny Novgorod among them, had no region, and towns of Moscow Oblast such as Khimki were put in the city of Moscow.
- **A second installation no longer takes over the first.** Started from another folder of the same name, it used to replace the app of the first copy and open its database without a word. The commands of the [installation](README.md#install) and the prompt for an agent now look for a copy first and start nothing when there is one. [What to do then, and how to run two copies](docs/configuration.md#a-copy-that-is-already-there).
- **The [prompt for an agent](docs/install-with-an-agent.md) can be pasted again.** Over a copy in the same folder it now only starts the containers that are there: nothing is built, recreated or updated. It also writes a hard rule as the condition alone, so Criteria no longer reads "Rejects when: Reject if…"; a rule saved that way can be shortened in Settings → Criteria.
- **The counts of pluses and minuses in the lists are rounded on every side,** also when a vacancy has only one of them.
- **The numbers next to Filtered and each rule in Evaluate match their lists:** they now count the vacancies rejected by the check of the card, and Filtered also those of blocked companies. The bubble of the Evaluate stage says "N filtered" for that number, no longer "by hard rules".
- **The README is also in [German](README.de.md), [Russian](README.ru.md) and [Spanish](README.es.md).** The other documents are in English only.
- **The link to an employer's page is no longer followed to `localhost` or a numeric local address** such as `127.0.0.1` or `192.168.…`, directly or by a redirect; names ending in `.localhost`, `.local` or `.internal` are refused too, and the text counts as not received. This does not cover every address of your network: other names, for example one without a dot, and some IPv6 addresses are still asked.
- **Settings → Sources links the terms of use of a site** from its card, whether the site is switched on or off, as the onboarding does.
- **Economy thinks before it rates a vacancy,** and is told that a hard rule is broken also when the text says so in other words or in passing. It used to rate such postings, above all long ones; it can still miss one. A batch of about ten vacancies takes Claude Haiku 5.5 longer, from about 20 seconds to a few minutes, and costs more, still less than a cent; the other steps, Balanced and Better stay as they are.
- **A running collection can be stopped,** also one started by the schedule: the button that starts a collection turns into Stop, in Collect → Runs, in the stage strip and on the Digest; the [REST API](docs/api.md) has `POST /api/runs/launches/{launchId}/stop`. The server sends no new request to a site, also in the middle of a long pause; what it found stays, and the run reads "Stopped by you", not as a problem. The next collection searches from the last complete one. The schedule itself does not change.
- **Two real towns with similar names are no longer offered for merging** in Settings → Places, such as Urdorf in Zürich and Aadorf in Thurgau, or Buchs in Aargau and Buchs in St. Gallen. A misspelt name, or one town stored twice, is still offered. [The rule](docs/configuration.md#places-that-look-alike).
- **A refused filter submission of your agent says what was stored.** The answers on places in the call stay stored when its verdicts are refused; the agent now reads which were stored and which refused, and that only the verdicts are to be sent again, where it used to read that nothing was stored and sent the places once more.
- **The towns of a country that is not yours are no longer downloaded for one vacancy abroad.** The server downloads them by itself only for the countries of the sites that are switched on and of their locations; one vacancy in India used to fetch all its towns, which made the database and every backup several times larger. A place you add yourself in Settings → Places brings the towns of its country as before. A country without its towns now says in Settings → Places that only its larger cities are found, and has a Download button. [Places data](docs/configuration.md#places-data).
- **The journal of runs says which model did what:** `GET /api/runs` names for each task of a built-in evaluation the provider and the model, and the provider next to the tokens and in the check of the cards. The app shows a run as before.
- **Settings → AI is a new page: each AI task has its own model and its own effort.** The eight tasks stand under Collect, Evaluate and Prepare. Economy, Balanced and Better fill them all at once, and any can be changed or, where the server can do without it, set to Off. The estimated price stands at the tasks it can be given for. The first key starts nothing by itself any more: the page suggests Balanced, and nothing runs until you save. The switch for the CV advice is now the task CV review, which can be Off. The effort is sent with every request and stands in the journal of runs; it is the one each model used before by itself, so the answers and the costs stay as they were. In the [REST API](docs/api.md) these are `GET` and `PUT /api/model/plan` and `GET /api/model/options`.
- **A failing model no longer costs a whole evaluation when the evaluation can do without it.** When company briefs or translations fail, they are off for the rest of the run, which says so once, counts what it left out and rates on. When the hard rules, the check of their rejections or the rating fail, the run ends, as before, and now names the task and the provider. A run asks for the list of models again before its first paid call, so a model the provider took away is noticed before anything is spent.
- **Deleting the key of a provider that tasks still use names these tasks first,** and takes their models away only when you confirm. The key can also be checked again and replaced there, and the page says when it cannot be read because the master key is another one.
- **Evaluate and Prepare can each be left to your agent,** with a switch between API models and the /jobs skill in Settings → AI. The server then starts no evaluation and sends no CV to a model, and the app names the `/jobs` command to run instead. The models you chose come back when you switch back, and `/jobs` works the same either way. The page also shows the commands that set the skill up, for macOS, Linux and Windows, and when an agent last called the server.
- **The check of the cards also works with a model whose price the server does not know,** within its limits of 200 cards and 60 seconds; the limit of 0.05 USD cannot hold for it. The 60 seconds now end a call in progress too.

### Updating

Nothing to do to update: the update is the same, and the database and the master key stay where they are. The stored documents change (schema 17), so an older version does not start on this database afterwards: take the backup first. Your models and limits stay as they are, and the key does not have to be entered again. Settings → AI looks different.

Spellings of places that were waiting for the evaluation are recognised by themselves in the background after the start, and their vacancies get the places; a spelling whose place you took off keeps waiting, and now shows under Unrecognised places. If you copied the /jobs skill and its agents instead of linking them, copy `jobs-filter` again ([how](docs/skill.md)): it no longer sends the places of a refused call once more. The guide on candidates comes from the server.

Offers to merge two different towns that are already in Settings → Places go away by themselves in the background after the start, or once the towns of the country are downloaded; no place is merged, moved or renamed. A merge you made before is not undone.

A spelling your agent or the evaluation answered "unsure" is not asked about again, also when the server had refused its country: set its place in Settings → Places.

If Russia is one of your countries and already among your places, the server downloads its towns from geonames.org again at the next start, in the background; when that fails, the old towns stay and it tries again at a later start. Places you have saved are not changed: check the regions of the towns of Russia in Settings → Places.

If you chose Russia, hh.ru appears in Settings → Sources, switched off; nothing is asked of the site until you switch it on.

Towns downloaded before stay in the database, in the export and in the backup, also those of countries that are not yours, and are still used; they are no longer downloaded again by themselves.

## 0.1.0 - 2026-12-23

Initial release. jobs-crawler collects vacancies from job sites, has an AI evaluate them by your criteria, and keeps track of your applications, all on your own machine.

**Before you start**

- **There is no login.** The app is made for one person and listens on `localhost` only: whoever reaches its port can read your data and spend money on your AI key ([SECURITY](SECURITY.md)).
- **Every site is off until you switch it on.** Some sites forbid automated access in their terms of use: read them first.
- **Evaluating needs an AI, collecting does not.** Your own agent does it over MCP, or the server does it with your Anthropic API key, which you pay for per token ([how to choose](README.md#connect-an-ai)). A built-in run has no money limit until you set one in Settings → AI.

**What it does**

- **Collect:** Switzerland with jobs.ch, SwissDevJobs and LinkedIn; Spain with Tecnoempleo and LinkedIn. At the button or on a schedule, with search words, locations and limits for each site. Titles you do not want are dropped, and the same vacancy from several sites is merged.
- **Evaluate:** your hard rules filter vacancies out, with the quote that did it. Pluses and minuses with weights make a score from 0 to 100 and a green, yellow or red band. The AI also writes a short brief of each company and can translate vacancies.
- **Review:** each vacancy with the reasons for its score. You shortlist it, or reject it with a reason.
- **Prepare:** how an applicant tracking system reads your CV and which words of a vacancy it lacks, without any AI. With an API key stored, general advice on the CV starts by itself after an upload, which sends its text to Anthropic and costs money: to prevent that, switch *CV advice* off in Settings → AI first.
- **Applied:** a timeline of each application and a reminder after 14 quiet days. The app never applies or writes to anyone for you.
- **Your data:** a database on your machine, with an export and a backup script. [What leaves it](README.md#your-data).
- **Interface:** English, German and Russian, a light and a dark theme, on a computer and a phone.
- **For agents and programs:** [MCP tools](docs/mcp.md), [the /jobs skill](docs/skill.md) for Claude Code and a [REST API](docs/api.md).

### Updating

Nothing to do: this is the first version.
