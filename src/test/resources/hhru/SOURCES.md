# hh.ru responses

Made up, not taken from the site. Each file repeats the structure of a page of hh.ru: an ordinary page around
`template#HH-Lux-InitialState`, whose text is the state of the page as JSON with escaped quotes. Only the fields the
adapter reads are there, with a few it must not trip over; every title, company, text, number and amount in them is
invented. `captchaKey` and `ddosGuard` stand for the words an ordinary state holds too, which are no sign of a check.

| File | Structure it repeats | What it holds |
|---|---|---|
| `search-first-page.html` | the search `/search/vacancy?text=<word>&area=113`: `vacancySearchResult` with `totalResults` and `vacancies`, each with `vacancyId`, `name`, `company{name, visibleName}`, `area{name}`, `publicationTime{$}`, `compensation` | three cards of 53 |
| `search-second-page.html` | the last page of the same search | one card of the first page again and a new one |
| `search-moscow.html` | a search in one region | one card |
| `search-empty.html` | a search that finds nothing: `totalResults` 0 and an empty list | none |
| `search-made-up.html` | a search page with what a real one rarely shows at once | pay per hour, a replaced currency, an amount too large for a year, a broken time, a company without `visibleName`, a card without company and area, one without title, a number written as text, the same card twice |
| `vacancy-open.html` | the page `/vacancy/<number>`: `vacancyView.vacancyFull.vacancy` with `vacancyId`, `status{archived}`, `description` as HTML, `keySkills`, `compensation` | an open vacancy |
| `vacancy-hourly.html` | the same page, `compensation` with `mode` `HOUR` and `perModeFrom`, `perModeTo` | pay per hour |
| `vacancy-archived.html` | the same page with `archived` true | a closed vacancy |
| `vacancy-other.html` | the same page | another vacancy number |
| `vacancy-without-status.html`, `vacancy-without-description.html`, `vacancy-skills-of-another-shape.html` | the same page with a part missing or changed | answers the adapter must not take for a vacancy without that part |
| `vacancy-not-found.html` | the page answered with 404: a state without a vacancy | none |
| `not-a-result.html` | a page of the site that is neither a search nor a vacancy | a state without either |
| `captcha.html`, `ddos-guard.html` | **assumed**, the look of the real pages is not known | a page without state that has the word `captcha` or `ddos-guard` |

What the adapter relies on:

- a page of a search holds up to 50 cards, and `totalResults` counts all of them: page `n` is the last one when
  `(n + 1) * 50` reaches the total;
- `area` is the number of a country or a region; the numbers are those the site gives in its search filter;
- `compensation.from` and `to` are per month; for another `mode` they are the site's own estimate, and what the
  employer named is in `perModeFrom` and `perModeTo`;
- `keySkills` is a list of words, empty when the vacancy names none;
- a vacancy taken down answers 404 or 410, or has `status.archived` true (the latter **assumed** from the field);
- a check is a refusal by status (403, 429, 451), a redirect to an address with `captcha`, `challenge`, `ddos` or
  `login`, or a page without the expected state that has one of the words above outside its templates.
