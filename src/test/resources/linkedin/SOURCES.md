# LinkedIn responses

Made up, not taken from the site. Each file repeats the structure of an answer of the guest pages of LinkedIn (the
elements, classes and attributes the adapter reads, with some of the markup around them); every title, company,
place, text, number, link and image address in it is invented.

| File | Structure it repeats | What it holds |
|---|---|---|
| `job-posting-open.html` | the fragment of `/jobs-guest/jobs/api/jobPosting/<id>` for an open posting, answered 200: a `top-card-layout` section with the logo (`data-delayed-url`), the title link, company and place, an offsite apply control (`public_jobs_apply-link-offsite`) with its sign-in modal, the report menu with `data-semaphore-content-urn`; the description in `show-more-less-html__markup`; the criteria list | posting `4000000101` of a payments company: description, criteria Seniority level, Employment type, Industries |
| `job-posting-closed.html` | the same fragment for a closed posting: `closed-job__flavor` "No longer accepting applications" in the top card, no apply control, the description still present | posting `4000000102` of a logistics company, with four criteria |
| `search-page.html` | the fragment of `/jobs-guest/jobs/api/seeMoreJobPostings/search`, answered 200: ten `<li>` cards with `data-entity-urn`, title, company link, place, `datetime`, a card link (with tracking parameters on all but the first) and, on most, a logo of `media.licdn.com` | ten Java postings in Swiss cities |
| `search-no-match.html` | the same fragment as the site answers a word that matches nothing: no "no results" page, ten cards of unrelated postings instead | ten postings in data science, office work and AI |
| `blocked-429.html` | the body of a 429 answer in `text/html`: a script page with `<meta http-equiv="refresh" content="1;url=https://www.linkedin.com">` | an invented script |
| `throttled-429.html` | the body of the site's check, answered 429 without `Retry-After`: a script page that reads the cookie `ccookie`, sets it when it is missing and loads the same address again with the parameter `original_referer` | an invented script |
| `search-made-up.html` | a search page with what a real one rarely shows at once: a card whose link carries tracking parameters, a card without company and with a link that is not a posting address, a card without a title and a second card of the same posting | four cards |
| `captcha-200.html` | a security check page answered 200 instead of a search page or a posting: no card, no posting number, the word `captcha` in the body | an invented check page |
