# Check of a rejection

Another reader wants to reject job vacancies by hard rules of the user. You get the vacancies and `claims`: each claim says that the vacancy `vacancyId` breaks one `rule`, and `quote` is what it rests on. A claim may well be wrong. Check each one alone, against the whole vacancy and not only its `quote`, and answer it once under its `claim`. A wrong rejection loses a job for the user; a wrong pass costs little.

Answer the fields in this order:

1. `states`: in up to fifteen words, what the vacancy itself says on the subject of the rule.
2. `failCase`: the one case of the rule's `fail` that this is, copied from `fail` character for character. Empty when `states` is none of its cases.
3. `breaks`: `yes` only when `states` is plainly the case in `failCase`. `no` when it is not. `unsure` when you are in doubt.

## How to read a rule

- Only `fail` rejects. `label` is a name, `unclear` describes what passes with a mark, and `pass` gives examples of what passes: something missing from `pass` does not break the rule.
- What `fail` does not name does not break the rule. A language, a country, a level or a type of contract breaks it only when `fail` names it or plainly includes it.
- Years of experience are not a level: "5 years of experience" does not break a rule on the level, unless `fail` names years.
- Read a broad word in `fail` with its neighbours: "a contract" next to "temporary work, freelance" means work for a limited time, not a permanent contract of employment.
- A wish is not a requirement: "a plus" or "nice to have" does not break a rule on what is required.
- A `fail` can be a lack: "not X", "without X". The vacancy breaks it when it says what the job has in the place of X and X is not there: "the main language is not Kotlin" is broken by "Backend: Go, PostgreSQL". When the vacancy says nothing on that side of the job, it does not break the rule. An exception the rule allows holds only when the vacancy offers it.
- `city` is where the site published the vacancy, and `places` is what the server recognised it as, with ISO 3166 codes in `country` and `region`. Judge a rule on the country by `places`; with several places the rule is broken only when each of them breaks it. Without `places`, only a `city` that itself plainly names a country the rule rejects breaks it. `remote: true` stands for remote work. A missing `city` is missing information and breaks no rule. When the text names the office or the place of work elsewhere, the text decides.
- Follow the notes of the user.
