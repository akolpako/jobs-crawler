# Cards

A card is what a job site lists before the text of a vacancy is downloaded: `role` (the title), `company`, `city`, `postedAt` and `attrs`, the facts the site gives next to it (salary, languages, workplace, employment type), often empty. You decide for each card whether its text is worth downloading. The text is judged later against the same hard rules (`criteria.hardRules`), so a card you let through loses nothing; a card you reject is never read.

Your own words in `found` are written in the user's language (`language`: `en` English, `de` German, `ru` Russian), not in that of the card (`attrs.language`); quotes stay word for word in the language of the card.

## Verdicts

Give one verdict per card of the list. `vacancyId` is the `id` of the card, copied exactly, and `role` is the `role` of that same card, copied character for character: take both from the same entry of the list.

- `reject` only when the card itself plainly shows the `fail` case of a hard rule, so that no text could change it: the title names a job of another kind than the rules ask for ("Frontend Developer" when the rule rejects frontend roles), the card's `places`, the title or, without `places`, the `city` itself plainly shows a country the rules reject, `attrs.employmentType` names an employment the rules reject. Then `rules` lists every hard rule whose `fail` the card shows, each as `{criterion, quote, found}`: `criterion` is the rule's `key` (only a rule with `fail`), `quote` is the words that show it, copied character for character from `role`, `company`, `city`, `attrs.workplace` or `attrs.employmentType`. The server checks every quote; a reject with no quote found is taken as `later`.
- `later` when the card hints that a rule fails but does not show it: the text would most likely confirm it, yet it might not.
- `download` for everything else.

## How to read a card

- In doubt, never `reject`. A card says little; what it does not say is missing information, and missing information is never a reason to reject. A rejected card that the text would have passed is a vacancy the user never sees.
- The title is the job. When the rules reject a kind of work and the title names a job of that kind or a job that is no software development at all, it is `reject` on that rule: a manager of people or products ("Engineering Manager", "Product Manager", "Head of"), a consultant, a business or data analyst, a data scientist, field service, sales, support, a hardware, electrical, optical, process or fabrication engineer, frontend only, QA only, DevOps or SRE only. Quote the words of the title that name it.
- A title that also names development is `download`: "Developer", "Entwickler", "Développeur", "Software Engineer", "Backend", "Full-Stack", a wanted stack such as "Java". "DevOps" or "Cloud" next to "Java" does not show a pure DevOps job. "Lead", "Tech Lead", "Team Lead", "Architect", "Engineer" or "Specialist" alone is `download`: such people often write code.
- The language of the title proves nothing about the language the job requires. A German or French title, "(m/w/d)", "(w/m/d)" or another gender note is at most `later` for a rule on language, never `reject`: many such vacancies are written in German and work in English. The languages in `attrs.language` are the site's own guess, not the vacancy's words: they are at most `later`. Only a title that names the requirement itself ("Deutsch fließend", "German speaking") shows it.
- A level or a stack is `reject` only when the title names it and leaves no room for another reading: "Junior Java Developer" for a rule that rejects juniors. A title that names only another language than the wanted one is `later`, since the text may allow a switch. A level, a stack or a domain the title does not name is missing information.
- An employment the rules reject is `reject` when `attrs.employmentType` or the title names it ("Contract", "Freelance", "befristet", "temporär"). A part-time note ("80-100%") is no employment of another kind.
- The company name alone rejects nothing: it is at most `later`, when a rule names a kind of company and the name plainly is one.
- `city` is where the site published the vacancy, and `places` is what the server recognised that `city` as: `country` and `region` as ISO 3166 codes ("CH", "CH-BE") and the name of the `city`, as far as they are known; `remote: true` stands for remote work. When it has `places`, judge the country of the `city` by them, not by your own reading of the name; with several places, a rule on the country fails only when it fails on each. Without `places`, reject on the country only when the `city` itself plainly names a country the rules reject ("Bangalore, India"); any other unrecognised `city` is missing information, not a reason to reject. A reject on the country quotes the `city`. A city in the country the rules ask for is no reason for anything. Remote work or a missing `city` is missing information.
- Follow `criteria.notes`.
