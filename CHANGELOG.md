# Changelog

What changed for someone who runs jobs-crawler, newest first. A version is a tag `vX.Y.Z` on `main`; `main` between two tags holds work that is not released yet. Install and update to the newest tag (see "Install" and "Update" in the [README](README.md)).

Each version says what an update asks of you under **Updating**: nothing, most of the time. The server brings the database forward on start, and an older server does not start on a newer database, so take a backup first (`scripts/backup.sh`): there is no way back but the backup. While no version is set yet, Unreleased describes the whole program: a change edits the line it touches or adds one next to it.

## Unreleased

Nothing yet.

## 0.1.0 - 2026-12-23

The first version. jobs-crawler collects vacancies from job sites, has an AI evaluate them by your criteria, and keeps track of your applications, all on your own machine.

**Before you start**

- **There is no login.** The app is made for one person and listens on `localhost` only: whoever reaches its port can read your data and spend money on your AI key ([SECURITY](SECURITY.md)).
- **Every site is off until you switch it on.** Some sites forbid automated access in their terms of use: read them first.
- **Evaluating needs an AI, collecting does not.** Your own agent does it over MCP, or the server does it with your Anthropic API key, which you pay for per token ([how to choose](README.md#choose-who-evaluates)).

**Collecting**

- Switzerland with jobs.ch, SwissDevJobs and LinkedIn; Spain with Tecnoempleo and LinkedIn.
- Each site has its own search words, locations and limits: pages per search, texts per run, the pause between requests, the time between runs and requests a day.
- Today's requests of a site are those sent: what a run reserved and did not send goes back to the day's budget when it ends.
- A site without search words finds nothing new: Settings → Sources says so at its keywords list, and so does the question before a collection.
- A site that writes the word "null" or "undefined" where a vacancy has no city is read as giving no city, and no place is named after that word.
- LinkedIn is asked with the TLS and HTTP/2 fingerprint of Chrome 154, and the headers name the same Chrome on macOS. The requests for employers' pages and logos name it too.
- A collection starts at the button or on a schedule. A site that blocks a request is left alone for 6 hours, and for up to 48 when it happens again and again. If the site itself asks for a longer wait, it gets up to 7 days.
- A server started without the schedule (`JOBS_SCHEDULE_ENABLED=false`) says so on Collect and in Settings → Schedule and promises no next run; the settings of the REST API say it as `scheduleRuns`.
- Titles you do not want are dropped, and the same vacancy from several sites is merged. Vacancies that wait for you are checked again and closed when the site has taken them down.

**Evaluating**

- Your hard rules filter vacancies out. Pluses and minuses with weights make a score from 0 to 100 and a green, yellow or red band.
- The filter is told that a hard rule rejects only on the case its *fail* names: *pass* lists examples, a required number of years is not a level, and naming the subject of a rule does not break it. The Employment rule of onboarding names a fixed-term contract in English and Russian, not any contract.
- Before the built-in evaluation stores a rejection by the filter, its model checks each failed rule once more. A rule it does not confirm is dropped, and a vacancy left without one goes on to the rating. The check is a very small paid call, made only when the filter rejects something; it counts in the cost of the run, whose calls name it a rejection check.
- The built-in evaluation's model is offered as marks only the hard rules with an *unclear* case, so it spends no tokens on a mark the server would drop.
- When the built-in evaluation's model answers a place under a wrong id, such as a vacancy's, the place is asked for again, and the run's call shows it as wrong. A place still without an answer is freed at once, not after 30 minutes, and the run passes it over.
- A city is no longer stored as its country. When the AI answers a place such as a town with the country alone, the server refuses it. The built-in evaluation asks again and shows the reason in the run's call; a place still wrong waits for the next run.
- The evaluation sees the country the server recognised for a vacancy's city. A rejection by the Country rule that rests only on a city inside your countries is not taken.
- In Settings → Criteria you pick the allowed countries of a hard rule that rejects, such as the Country rule. Onboarding gives its Country rule the countries you pick there.
- A slip of the built-in evaluation's model does not cost a rating: words or a quote for a plus or minus it did not mark are sent back and, if they stay, left out.
- A rejection at the rating step filters the vacancy out with its rule and quote. The model and the agent now say `rate` or `reject` for every vacancy; an answer without it, or one that contradicts itself (`reject` without the rule and quote, `rate` with them), is asked again instead of being stored as a red rating. The server does not read the summary for a rejection: `rate` with a summary that tells one is still stored as a rating.
- With the built-in evaluation the model has to name the rule and the quote right after it says `reject`, before anything else of its answer, so that its rejection is stored on all three tiers instead of ending as a skipped vacancy. The judgement stays the model's: on Economy it may still rate a vacancy that breaks a hard rule, or reject one that does not.
- A rating that is sent back names every reason at once, an empty summary first, in the built-in evaluation and over MCP, so that one correction mends it.
- The AI also writes a short brief of each company from a web search, and can translate vacancies into your main language.
- Without an API key, Evaluate → To evaluate says above the list to run `/jobs evaluate` in Claude Code, and the bubble of the grey play button names the key and the command.
- With your API key, an evaluation starts only when you press the button. You set how many vacancies each step of a run takes and, if you want a limit, how many dollars a run may spend. A built-in run no longer starts a batch, brief or translation whose estimated price would take it past its money limit: a batch shrinks to what is left, and the run ends at the limit when not one vacancy, or not the whole company that comes next, fits, or when it left a brief or translation unwritten for want of money. Only the corrections of a batch already started can take the cost a little over it.
- No money limit by default; set one in Settings → AI. The estimate shows the first run, briefs of every company included, and Settings → AI also what later runs cost. On Balanced, 100 new vacancies are estimated at about $7.40 for a first run and $3.80 for a later one.
- Claude Opus 5.6 and Claude Sonnet 5.6, chosen by hand in Settings → AI, are asked for their answer in a way they accept, and their price is known, so a run on them counts its cost. An answer such a model could not bring into the asked form is dropped and asked for once more. No tier picks them yet.
- The pane of a built-in run shows its money limit and how far the run went over it.
- The pane of a built-in run names a place whose answer was not taken, and why.
- A run that stops on a fault of the server gives its cause and says where the server's log is, so you have something to put into an issue.
- An optional check lets the AI sort out new vacancies by their cards before their texts are downloaded. It is off by default, is switched on per site, needs your API key and has [its own limits](docs/ai.md#card-check-in-the-collect).

**Reviewing and applying**

- Review shows each vacancy with the reasons for its score. You shortlist it, or reject it with a reason.
- A translated vacancy text says that quotes are marked in the original only when one is.
- Applied keeps a timeline of each application and reminds you to follow up after 14 quiet days. The app never applies or writes to anyone for you.
- A company you rename keeps its old name as an alias, so the next collection still finds it, with its block, watch and duplicates. A vacancy of a known company is shown under the company's name everywhere, its page says "On the site: …" with the name the site gave when it differs, the company form tells that the old name stays as an alias, and the search finds it by the company's name or any alias.
- A company brief is plain text, paragraphs and lists: Markdown signs in it, also in a brief stored before, are not shown.
- Evaluate → Runs says how many vacancies of an agent run passed or were rated and how many were filtered out. Answers of the agent that the server sent back are folded behind one line, and are shown as errors only when the run failed.

**Your CV**

- Upload one CV, a PDF or a Word file (.docx). Without any AI, the app shows how an applicant tracking system reads it and which words of a vacancy it lacks.
- The AI can give advice on the CV. With an API key stored, *CV advice* is on by default: general advice starts by itself right after an upload, which sends the text of the CV to Anthropic and costs money. To prevent that, switch *CV advice* off in Settings → AI before you upload. Advice for one vacancy starts only at its button. The limits of an evaluation run do not cover either.

**Your data and your key**

- Everything is stored in a database on your machine. [What leaves it](README.md#your-data): the AI gets the vacancies, your criteria and the names of companies. It gets the text of your CV only for advice; [the built-in advice](docs/ai.md#your-cv) hides e-mail addresses, phone numbers and links, but not your name, address and employers.
- The API key is stored encrypted, and its master key is in a file outside the database. Whoever can read both reads the key, and whoever reaches the port can spend money on it ([master key](docs/configuration.md#master-key)).
- Settings → Export / import saves your configuration or the whole database as a zip. Even the full export leaves out your CV, the AI settings with the key, and the journal of model calls.
- `scripts/backup.sh` makes the copy to restore from. It holds your CV, but not the API key or the master key.

**The interface, the API and MCP**

- The app opens with a short onboarding. Its last page shows what you entered, with a link to change each line. It speaks English, German and Russian, has a light and a dark theme, and fits a phone.
- On its page about who evaluates, the agent is chosen first, so "Next" does not wait for a choice.
- An agent works through the [MCP tools](docs/mcp.md); for Claude Code there is [the /jobs skill](docs/skill.md), whose report takes its numbers from the server and lists the first 10 of a long red band. Programs can use the [REST API](docs/api.md).

### Updating

- A new installation has nothing to do. For every later version, take a backup first and then move to the newest tag: [Update](README.md#update) in the README.
- A city stored earlier as the word "null" or "undefined" is removed on the first start after the update, together with the places it gave the vacancy, that spelling, and a place of that name that nothing else uses. A place of that name still in use stays and is named in the server's log: rename or merge it in Settings → Places. Take a backup before updating (`scripts/backup.sh`).
- A stored money limit of exactly $2.00, the old default, is cleared on the first start after the update: a run then has no money limit. Take a backup before updating (`scripts/backup.sh`), and set the limit again in Settings → AI if you meant it.
- Places that the AI stored as a country though they name something else, such as a town, wait for the AI again after the first start; places you set yourself stay. The next evaluation run asks for them, which costs a few calls of the filter model. Vacancies already evaluated keep their status and score: to judge them again by the right country, save the criteria with re-evaluation in Settings → Criteria once that run is done. Take a backup before updating (`scripts/backup.sh`).
- If you set `jobs.linkedin.curl.target` (`JOBS_LINKEDIN_CURL_TARGET`) by hand, set it to `chrome154` or remove it, so that the profile and the headers name the same Chrome.
- A company renamed before this version does not know its old name: add it as an alias, or merge the second record.
- Criteria written before this version get the country check only once the countries are picked on the Country rule, in Settings → Criteria (over MCP or REST: `countries` of the hard rule).
- A vacancy that an earlier version rated red although its summary tells a rejection stays as it is: nothing changes it by itself. Reject it in Review, or have it judged again with **Save and evaluate again** in Settings → Criteria after a change of the criteria; that sends every evaluated vacancy without a decision of yours back, as far as it was posted within the days set for it. A single rated vacancy cannot be sent back.
- `evaluation_submit_rating` needs the new field `verdict`. A copy of the /jobs skill made earlier goes on working: the guide comes from the server, and a call without the field is refused with what to add.
- If you copied the /jobs skill and its agents rather than linked them, make the copy again after an update: [the /jobs skill](docs/skill.md).
- The check of the filter's rejections works from the next built-in run on, with nothing to set. Vacancies filtered out before stay as they are.
- If your Employment rule says "a contract" (in Russian "контракт"), as onboarding used to write it, change it to "a fixed-term contract" ("срочный контракт") in Settings → Criteria: saved rules are not changed for you, and the old words can reject a permanent job. The change of the filter guide needs no new copy of the /jobs skill: the guide comes from the server.
