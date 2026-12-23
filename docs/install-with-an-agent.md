# Install with an agent

Instead of typing the commands and clicking through the onboarding, you can ask a coding agent with a terminal (Claude Code, or another one) to do both: it installs the copy, asks you what you look for, and saves the configuration after you have seen it.

What stays yours, whatever the agent is told:

- **Switching a site on.** Some sites forbid automated access in their terms. The agent leaves every site off; you read the terms and switch a site on in Settings → Sources.
- **The API key.** If you want the built-in evaluation, you enter the key yourself in Settings → AI, on the machine itself.
- **Your CV.** You upload it on the Prepare screen.

## The prompt

Open the agent in the folder where the copy should live and paste this:

```text
Install jobs-crawler on this machine and set it up with me.

1. Install. Check that `docker compose version` and `git --version` answer; if one is missing, tell me
   what to install and stop. Before you clone or start anything, look for a copy that is already here:
   `docker volume ls -q | grep -x jobs-crawler_mongo-data`. If it prints the name, a second copy would
   take over the database of the first. `docker compose ls -a` shows the folder of the first copy: if it
   is ./jobs-crawler here, change nothing in it (updating it is my own step, under Update in its README):
   run only `docker compose start` there, which neither builds nor recreates anything, and wait for the
   health answer below. Ports 8731 and 27731 are then busy with that copy itself: that is fine. If it is
   another folder or none is shown, tell me and stop.
   Without a copy, check that nothing listens on port 8731 or 27731; if something does, tell me which
   process and stop. Then clone https://github.com/akolpako/jobs-crawler into ./jobs-crawler (if the
   folder is already a clone, leave it as it is), check out the newest version in it
   (`git checkout "$(git tag --sort=-v:refname | head -n 1)"`) and run `docker compose up -d --build`. The
   first build takes several minutes. Wait until http://localhost:8731/actuator/health answers UP.

2. Look before you ask. Read README.md of the clone, and `api/openapi.yaml` for the body of
   `POST /api/onboarding` (OnboardingRequest). Then GET http://localhost:8731/api/onboarding.
   If `needed` is false the copy is configured already: change nothing, tell me so, and go to step 6.

3. Ask me, one topic at a time, in the language I write in. Offer the defaults and let me keep them:
   - the language of the interface: en, de or ru;
   - the countries I look for work in, from GET /api/onboarding/countries;
   - one to five search words (the countries' answer offers some in their languages);
   - the title filter: words a job title must contain, and words that drop it;
   - hard rules: what is unacceptable to me (level, languages, country, kind of employment…),
     each as a label and the condition that rejects, such as "Junior, internship". Write no "reject if"
     in front of it, in any language: Criteria puts "Rejects when" there itself;
   - pluses and minuses, each with a weight: positive for a plus, negative for a minus
     (the app's own defaults go from 1 to 3);
   - whether to collect every day.
   Write nothing I did not say. If I am unsure, propose and wait for my answer.

4. Show me the whole configuration as a short list and wait for my yes.

5. Save it with one POST /api/onboarding. Number the pluses and the minuses from 1 (`n`). Name every
   site of GET /api/sources in `sources`, each with `enabled: false`, so that it gets the search words:
   you never switch a site on. If the server refuses, its answer says which part is
   wrong: fix that part with me and send it again. An answer 409 means somebody configured the copy
   meanwhile: stop there.

6. Connect the agent's own evaluation, if I use Claude Code: write `.mcp.json` with the server `jobs`
   at http://localhost:8731/mcp in the folder I name, and install the skill and its subagents as the
   README says. Ask before you write outside the clone.

7. Tell me what is left for me: read the terms of each site and switch on the ones I want in
   Settings → Sources; upload my CV on Prepare if I want it checked; enter an API key in Settings → AI
   if I want the built-in evaluation. Then `/jobs run`, or the play button on Collect.

Rules. Never run `docker compose down -v`: it deletes the database. Send no request
to a job site and start no collection. Ask me for no API key and no password. After step 5 the settings,
sites and criteria change only in the app, by me: do not change them through the REST API. What I
tell you about myself stays in this conversation and in the copy.
```

## What the agent uses

The same doors as the app: `GET /api/onboarding/countries` for what a country offers, `GET /api/sources` for the sites, and one `POST /api/onboarding`, the request the last page of the onboarding sends. The server checks it as it checks the app's, answers a refusal that names the part at fault, and takes it only while the copy has no settings: a second one is refused with `409`.

After that the agent has no way to the settings, by design: criteria, sites and title rules change in Settings, or through a proposal of the `/jobs` skill that you accept.
