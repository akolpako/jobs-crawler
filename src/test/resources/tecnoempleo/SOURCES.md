# Tecnoempleo responses

Made up, not taken from the site. Each file repeats the structure of a page of www.tecnoempleo.com (the elements,
classes, attributes and JSON-LD fields the adapter reads, with some of the markup around them, cut down to a few
cards); every title, company, place, text, number, amount, link and image address in it is invented. The script
`/cdn-cgi/challenge-platform/…` in the head stands for the detector the site puts into every ordinary page.

| File | Structure it repeats | What it holds |
|---|---|---|
| `search-first-page.html` | the search `/ofertas-trabajo/?te=<word>`, answered 200: `link[rel=next]` in the head, the search form `form#pre` with `select#pr` of province numbers, then per card an anchor `a[name=rf-…]` followed by its block: the title link in `h3`, the company link right after it, and a right column `div.col-lg-3` with the date `dd/mm/yyyy` (on some an "Actualizada" badge), the place in `<b>` with the form of work in brackets and "y otras" after it (or `<b>100% remoto</b>`), the function and, on some, "N€ - N€ b/a"; the counter "1-30 de N" and the pagination with "siguiente" | three cards: hybrid in Madrid with a yearly salary, remote with a yearly salary, on site in Valencia without salary |
| `search-last-page.html` | the last page of a search in a province (`&pr=263&pagina=N`): `link[rel=prev]` and no `link[rel=next]`, the same form and card markup, pagination without "siguiente" | one card in Madrid |
| `search-empty.html` | a search that finds nothing, answered 200: the same search form `form#pre` with `select#pr`, no card and no `link[rel=next]`, a "no offers" block instead | none |
| `search-made-up.html` | a search page with what a real one rarely shows at once, in the card markup above: a link to another host, a path with `%2F`, a title with `.` and `+`, the same posting twice, a path with an encoded `ñ`, a card without title, a monthly amount and a single yearly amount | six cards, two of them usable |
| `vacancy-open.html` | a posting page answered 200: `link[rel=canonical]` and `og:url` with the whole path, the title `h1[itemprop=title]`, the company, the badges, `[itemprop=description]` with a heading and the text with `<br/>`, the side list `div.col-lg-4 ul.list-unstyled` whose rows `li.list-item` hold a value `span.float-end` and a label `span.d-inline-block` (and a last row of technology buttons without label), the footer contact list, and one top-level JSON-LD `JobPosting` with `title`, `description` (one line), `identifier` (a `PropertyValue`), `datePosted`, `directApply`, `employmentType`, `hiringOrganization{name, logo}`, `jobLocation.address`, `jobLocationType` `TELECOMMUTE`, `applicantLocationRequirements` and `baseSalary` (`MonetaryAmount` in `EUR` with `minValue`, `maxValue` and `unitText` `YEAR`) | a remote Java posting with a salary row; its text has a hidden span and the word "captcha" |
| `vacancy-other.html` | the same page whose canonical address is of another posting, JSON-LD without `jobLocationType` and `baseSalary` | another posting number |
| `vacancy-without-description.html` | the same page without `[itemprop=description]`, JSON-LD without `jobLocationType` and `baseSalary` | the text only in the JSON-LD `description` |
| `vacancy-foreign-logo.html` | the posting page of `vacancy-open.html` with the company's logo on another host | an invented logo address |
| `not-a-result.html` | a page of the site that is neither a search nor a posting: no search form, no JSON-LD | an invented home page |
| `check.html` | a check page as Cloudflare answers it instead of a page: `cf-chl` and `cf-turnstile` markers, the `chl_page` script | an invented check |

What the adapter relies on:

- an empty search keeps the search form `form#pre` with `select#pr` and has no card, so the form is what tells a
  search page from another page;
- the last page of a search has no `link[rel=next]`; `pagina` works without cookies;
- `pr=<number>` of `select#pr` limits the search to a province; the 52 numbers are those of that select;
- a posting taken down long ago answers 404 with an ordinary page and no `link[rel=canonical]`; 404 and 410 are
  the only signs of a taken down posting;
- the JSON-LD of a remote posting with a salary has `jobLocationType` `TELECOMMUTE` and `baseSalary` per `YEAR`,
  which the adapter reads; a posting without them has neither field.
