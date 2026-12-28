<h1 align="center">
  <a href="docs/images/banner-light.svg#gh-light-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/banner-narrow-light.svg">
    <img src="docs/images/banner-light.svg" alt="jobs-crawler: stop wasting time on the wrong jobs" width="100%">
  </picture></a>
  <a href="docs/images/banner-dark.svg#gh-dark-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/banner-narrow-dark.svg">
    <img src="docs/images/banner-dark.svg" alt="jobs-crawler: stop wasting time on the wrong jobs" width="100%">
  </picture></a>
</h1>

<p align="center">
  <b>English</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.es.md">Español</a>
</p>

<p align="center">
  <b>Collects vacancies from job sites, has an AI score them by your criteria, and tracks your applications.</b><br>
  Runs on your own machine. The AI is your own agent, or Claude, an OpenAI model or a Google model with your API key.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache%202.0-blue" alt="License: Apache 2.0"></a>
  <a href="https://github.com/akolpako/jobs-crawler/actions/workflows/ci-queue.yml"><img src="https://github.com/akolpako/jobs-crawler/actions/workflows/ci-queue.yml/badge.svg?branch=main" alt="CI"></a>
  <a href="CHANGELOG.md"><img src="https://img.shields.io/github/v/tag/akolpako/jobs-crawler?label=version&color=blue" alt="Version"></a>
</p>

<p align="center">
  <a href="#install">Install</a> ·
  <a href="#connect-an-ai">Connect an AI</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#countries-and-sites">Countries and sites</a> ·
  <a href="#limitations">Limitations</a> ·
  <a href="#update">Update</a> ·
  <a href="#your-data">Your data</a> ·
  <a href="#documentation">Docs</a>
</p>

<p>
  <a href="docs/images/pipeline-light.svg#gh-light-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/pipeline-narrow-light.svg">
    <img src="docs/images/pipeline-light.svg" alt="Five stages: Collect searches your sites, Evaluate has the AI score each vacancy with reasons, Review is where you shortlist or reject, Prepare (optional) fits your CV, Applied tracks the answers" width="100%">
  </picture></a>
  <a href="docs/images/pipeline-dark.svg#gh-dark-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/pipeline-narrow-dark.svg">
    <img src="docs/images/pipeline-dark.svg" alt="Five stages: Collect searches your sites, Evaluate has the AI score each vacancy with reasons, Review is where you shortlist or reject, Prepare (optional) fits your CV, Applied tracks the answers" width="100%">
  </picture></a>
</p>

<a href="docs/images/tour-light.gif#gh-light-mode-only"><picture><img src="docs/images/tour-light.gif" alt="A day with jobs-crawler: the Digest, a vacancy filtered out with the quote that did it, the review of the green band with the keyboard, an application marked as sent" width="100%"></picture></a>
<a href="docs/images/tour-dark.gif#gh-dark-mode-only"><picture><img src="docs/images/tour-dark.gif" alt="A day with jobs-crawler: the Digest, a vacancy filtered out with the quote that did it, the review of the green band with the keyboard, an application marked as sent" width="100%"></picture></a>

<p align="center"><sub>Made-up data: no company and no vacancy in these pictures exists.</sub></p>

## Install

You need [Docker](https://docs.docker.com/get-docker/) with Compose, and Git. On Windows, run the commands in [WSL](https://learn.microsoft.com/windows/wsl/install).

```sh
git clone https://github.com/akolpako/jobs-crawler.git
cd jobs-crawler
git checkout "$(git tag --sort=-v:refname | head -n 1)"
docker volume ls -q | grep -x jobs-crawler_mongo-data || docker compose up -d --build
```

This takes the newest version and starts it, unless this machine already has a copy. The first build takes several minutes. Then open <http://localhost:8731>.

If it only prints `jobs-crawler_mongo-data`, nothing was started: a second copy would take over the database of the first. [What to do then](docs/configuration.md#a-copy-that-is-already-there).

> [!WARNING]
> There is no login. Anyone who reaches the port can read and change all your data, your CV included, and spend money on your AI key. The app listens on `localhost` only: do not open its port to a network. More in [SECURITY](SECURITY.md).

### Set it up

The app starts with a short onboarding. Most pages have defaults you can keep, and everything can be changed later in Settings.

> [!IMPORTANT]
> Every site is off until you switch it on. Some sites forbid automated access in their terms of use: read them first.

1. **What you look for:** your countries, one to five search words, and the words a job title must or must not have.
2. **What matters to you:** hard rules that drop a vacancy, and pluses and minuses with weights that score the rest.
3. **Where to search:** switch on the sites you want.
4. **Who evaluates:** your agent or your API key, see [Connect an AI](#connect-an-ai).

<details>
<summary><b>See the onboarding</b> (30 seconds)</summary>
<br>
<a href="docs/images/onboarding-light.gif#gh-light-mode-only"><picture><img src="docs/images/onboarding-light.gif" alt="The ten pages of the onboarding: language, country, search words, title filter, hard rules, pluses and minuses, sources, evaluation, CV and a summary" width="100%"></picture></a>
<a href="docs/images/onboarding-dark.gif#gh-dark-mode-only"><picture><img src="docs/images/onboarding-dark.gif" alt="The ten pages of the onboarding: language, country, search words, title filter, hard rules, pluses and minuses, sources, evaluation, CV and a summary" width="100%"></picture></a>
</details>

Then press the play button on **Collect**. To have the vacancies scored, connect an AI.

### Or let an AI agent do it

Give Claude Code, or another coding agent with a terminal, the prompt from [Install with an agent](docs/install-with-an-agent.md). It installs the app, asks what you look for and saves the configuration after your yes. Switching the sites on stays with you.

## Connect an AI

Collecting needs no AI, scoring does. Use your agent, your API key, or both.

| | Your agent | Your API key |
|---|---|---|
| **You need** | [Claude Code](https://claude.com/claude-code), or another agent that speaks MCP | an API key of Anthropic, OpenAI or Google |
| **You pay** | with the plan of your agent | per token; a money limit for each run if you set one |
| **You start it** | in the chat: `/jobs run` in Claude Code | the play button on Evaluate |

### The /jobs skill

The skill is written for Claude Code. Install it from the root of this repository:

```sh
mkdir -p ~/.claude/skills ~/.claude/agents
ln -sfn "$PWD/claude/skills/jobs" ~/.claude/skills/jobs
ln -sf "$PWD"/claude/agents/jobs-*.md ~/.claude/agents/
```

In the folder where you start Claude Code, add a `.mcp.json`:

```json
{"mcpServers": {"jobs": {"type": "http", "url": "http://localhost:8731/mcp"}}}
```

Now `/jobs run` collects, evaluates and reports. [All commands, and the setup on Windows](docs/skill.md). Another agent connects to the same address and gets the same [MCP tools](docs/mcp.md), without the skill.

### Your API key

Enter the key in Settings → AI and, if you want, a money limit for each run, then save the models the page suggests; the first run costs most, as every company gets a brief. Evaluation starts only when you press the button. [What is sent to the provider](docs/ai.md).

| Provider | You need | Tested |
|---|---|---|
| Anthropic | an Anthropic API key | with the real service |
| OpenAI | an OpenAI API key | not with the real API yet, only on made-up answers written from its documentation; [open an issue](https://github.com/akolpako/jobs-crawler/issues/new/choose) if something fails |
| Google Gemini | a Gemini API key | filtering and rating of vacancies with the real API; the rest only on made-up answers written from its documentation; [open an issue](https://github.com/akolpako/jobs-crawler/issues/new/choose) if something fails |

Without an API key, the [/jobs skill](#the-jobs-skill) of Claude Code runs the AI tasks instead.

> [!NOTE]
> With a key and models saved, advice on your CV starts by itself after you upload it: this sends its text to the provider of the model (Anthropic, OpenAI or Google) and costs money. To prevent it, set *CV review* to Off in Settings → AI and save before the upload.

## How it works

1. **Collect.** The server searches your sites, on a schedule or at the button. It drops wrong titles and merges duplicates.
2. **Evaluate.** The AI applies your hard rules and marks pluses and minuses. The server turns them into a score from 0 to 100 and a green, yellow or red band.
3. **Review.** You see each vacancy with the reasons for its score and a brief of the company, and shortlist or reject it.
4. **Prepare** (optional). The app shows how an applicant tracking system reads your CV and which words of the vacancy it lacks. The AI can add advice. You send the application yourself.
5. **Applied.** You note the answers on a timeline. After 14 quiet days the app reminds you to follow up.

With the schedule on, a server that missed more than a day [collects as soon as it starts](docs/api.md).

<table>
  <tr>
    <td width="50%"><a href="docs/images/rules-light.png#gh-light-mode-only"><img src="docs/images/rules-light.png" alt="Settings, Criteria: the hard rules, each with what rejects a vacancy and what leaves it unclear"></a><a href="docs/images/rules-dark.png#gh-dark-mode-only"><img src="docs/images/rules-dark.png" alt="Settings, Criteria: the hard rules, each with what rejects a vacancy and what leaves it unclear"></a><br><b>Your rules.</b> What rules a vacancy out, in your words.</td>
    <td width="50%"><a href="docs/images/filtered-light.png#gh-light-mode-only"><img src="docs/images/filtered-light.png" alt="Evaluate, Filtered: a vacancy filtered out for its level and its language, with the two quotes"></a><a href="docs/images/filtered-dark.png#gh-dark-mode-only"><img src="docs/images/filtered-dark.png" alt="Evaluate, Filtered: a vacancy filtered out for its level and its language, with the two quotes"></a><br><b>Filtered out, with the quote.</b> The words of the vacancy that broke a rule.</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/images/rated-light.png#gh-light-mode-only"><img src="docs/images/rated-light.png" alt="Review: a vacancy with a score of 95, its pluses, salary, place and the buttons to shortlist or reject it"></a><a href="docs/images/rated-dark.png#gh-dark-mode-only"><img src="docs/images/rated-dark.png" alt="Review: a vacancy with a score of 95, its pluses, salary, place and the buttons to shortlist or reject it"></a><br><b>A score with reasons.</b> Shortlist or reject with one key.</td>
    <td width="50%"><a href="docs/images/prepare-light.png#gh-light-mode-only"><img src="docs/images/prepare-light.png" alt="Prepare: which technical words of a vacancy the CV has and which it lacks"></a><a href="docs/images/prepare-dark.png#gh-dark-mode-only"><img src="docs/images/prepare-dark.png" alt="Prepare: which technical words of a vacancy the CV has and which it lacks"></a><br><b>Your CV against the vacancy.</b> The words it has, and those it lacks.</td>
  </tr>
</table>

The interface speaks English, German and Russian, has a light and a dark theme, and fits a phone.

## Countries and sites

| Country | Sites |
|---|---|
| <img src="docs/images/country-ch.svg" width="20" height="15" alt=""> Switzerland | jobs.ch, SwissDevJobs, LinkedIn |
| <img src="docs/images/country-es.svg" width="20" height="15" alt=""> Spain | Tecnoempleo, LinkedIn |
| <img src="docs/images/country-ru.svg" width="20" height="15" alt=""> Russia | hh.ru, LinkedIn |

The [terms of hh.ru](https://hh.ru/terms) forbid automated collection: whether to switch it on is your decision. LinkedIn is blocked in Russia and has almost no vacancies for the country.

More countries will follow. [How to add a country or a site](docs/countries.md).

## Limitations

- Made for one person: there is no login, and it listens on `localhost` only.
- It never applies or writes to anyone for you.

## Update

In the `jobs-crawler` folder, with the app running. The first line backs up the database:

```sh
scripts/backup.sh ~/backups/jobs
git fetch --tags
git checkout "$(git tag --sort=-v:refname | head -n 1)"
docker compose up -d --build
```

The server updates the database by itself on start. There is no way back except [the backup](docs/configuration.md#backup-and-restore). If you copied the /jobs skill instead of linking it, copy it again ([how](docs/skill.md)). What changed, and whether you have to do anything: [CHANGELOG](CHANGELOG.md).

## Your data

Everything is stored in the MongoDB on your machine. This is what leaves it:

- **To the AI** (your agent, or Anthropic, OpenAI or Google with your key): the vacancies and your criteria. The text of your CV goes there only for advice on it, which [your API key](#your-api-key) starts at the upload.
- **To the AI's web search:** the names of companies, for their briefs.
- **To the job sites you switched on:** your search words and locations.
- **To employers' sites:** requests for the page of a vacancy whose text the job site does not give in full.
- **Downloads:** company logos, from the job sites and the companies' own, and the towns of your countries from geonames.org.

## Documentation

| Use it | Change it |
|---|---|
| [Configuration](docs/configuration.md): ports, backup, export and import | [Contributing](CONTRIBUTING.md) |
| [The /jobs skill](docs/skill.md) and [MCP](docs/mcp.md) | [Development](docs/development.md) and [Architecture](docs/architecture.md) |
| [Evaluation with an API key, and the CV](docs/ai.md) | [REST API](docs/api.md) |

Found a bug, or a site stopped working? [Open an issue](https://github.com/akolpako/jobs-crawler/issues/new/choose), without texts of vacancies or personal data.

## Disclaimer

jobs-crawler is an independent open-source project, built for one person's own job search.

- **No affiliation.** It is not affiliated with, authorized or endorsed by LinkedIn, JobCloud (jobs.ch), SwissDevJobs, Cyberempleo S.L. (Tecnoempleo) or HeadHunter (hh.ru); their names are trademarks of their owners.
- **Your responsibility.** Every source is off until you switch it on. Complying with the terms of use of the sites and with the law of your country is your sole responsibility.
- **Your own use.** What the tool collects stays on your machine and is not meant to be republished or resold.
- **No warranty.** See [LICENSE](LICENSE).

If you operate one of these sites and want it removed, open an issue.

## License

Apache-2.0, see [LICENSE](LICENSE) and [NOTICE](NOTICE). The places data and the fonts keep their own licences, named in `NOTICE`.
