# The /jobs skill

`claude/` holds a Claude Code skill that drives the server through the [MCP tools](mcp.md), and the three subagents it starts (`jobs-filter`, `jobs-rating`, `jobs-logos`). The server does not read it; it lies here so that it can be installed next to the `.mcp.json` from [MCP](mcp.md), which it needs.

| Command | Does |
|---|---|
| `/jobs collect` | starts a collection, waits for it, finds missing company logos (`jobs-logos`) and reports per source |
| `/jobs evaluate` | the hard rules (`jobs-filter`), the rating with company briefs and translations (`jobs-rating`), then the review by band and proposals to change rules; no request to a job site |
| `/jobs run` | `/jobs collect`, then `/jobs evaluate` |
| `/jobs logos` | only the missing company logos |
| `/jobs prepare [vacancy]` | checks the uploaded CV against a shortlisted vacancy, like the Prepare screen; "I sent it" sets `applied` |
| `/jobs status [folder]` | the applications with their next step, those due a follow-up (with a draft letter) or without an answer, and a check against the application notes of a folder |
| no command | events of an application in your words (interview, rejection, offer, withdrawn, follow-up sent) and registering one sent outside the pipeline |

The numbers of the report of `/jobs evaluate` are the server's: what this run rated, and, apart from it, what waits for your decision. The review in the report lists green, yellow and the watch list whole and the first 10 of red, with the number of all of them in the heading; the rest is in the UI.

The texts the skill stores on the server, briefs and rating summaries among them, are in your main language, whatever language the vacancy or the web pages are in; the server refuses a brief or a summary clearly in another.

Install the skill for all your projects (the project you run it in still needs the `.mcp.json`, or add the `jobs` server in your user scope):

```sh
mkdir -p ~/.claude/skills ~/.claude/agents
ln -sfn "$PWD/claude/skills/jobs" ~/.claude/skills/jobs
ln -sf "$PWD"/claude/agents/jobs-*.md ~/.claude/agents/
```

or copy it into one project, which also needs the `.mcp.json`:

```sh
mkdir -p <project>/.claude/skills <project>/.claude/agents
rm -rf <project>/.claude/skills/jobs
cp -R claude/skills/jobs <project>/.claude/skills/jobs
cp claude/agents/jobs-*.md <project>/.claude/agents/
```

On Windows, in PowerShell (a copy for all your projects; `<project>\.claude` instead of `$HOME\.claude` for one):

```powershell
New-Item -ItemType Directory -Force "$HOME\.claude\skills", "$HOME\.claude\agents" | Out-Null
Remove-Item -Recurse -Force "$HOME\.claude\skills\jobs" -ErrorAction SilentlyContinue
Copy-Item -Recurse claude\skills\jobs "$HOME\.claude\skills\jobs"
Copy-Item claude\agents\jobs-*.md "$HOME\.claude\agents\"
```

Run the commands from the repository root. A symlink follows the checkout (the newest version, see [Update](configuration.md#update)); a copy has to be made again.

The MCP server must be named `jobs`: the subagents list their tools as `mcp__jobs__…`. The links to the UI in the skill's answers use the address of that server in the project's `.mcp.json` without `/mcp`, and `http://localhost:8731` when the project has no such file.

The skill reads a few keys of `.config/jobs-crawler/profile.yaml` in your home folder, all optional: `applications`, the folder of application notes `/jobs status` checks (or name it in the command); `style`, the style rules of a follow-up letter (`style.skill`, a skill to load, and `style.rules`, a file, with `style.section` for one section of it; no key: none). Without them the commands work and skip that part. What a follow-up letter says about you comes only from the CV you uploaded on Prepare.

An application note is a Markdown file named like its company folder: `<folder>/<Company>/<Company>.md`, and `<folder>/<Company>/<Position>/<Company>.md` for a further application to the same company; other files of the folder are not read. `/jobs status` takes `company`, `role`, `link`, `applied` (the date sent; a note without it is skipped), `channel` and `salary` from the frontmatter and the link to the vacancy in the UI from the text. An event you tell the skill adds a line under the heading `## Timeline`, or under the heading the note already has for it, and a changed status updates the free text `status` of the frontmatter. Nothing else in a note is changed.
