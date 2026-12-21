# jobs.ch responses

Made up, not taken from the site. Each file repeats the structure of a JSON answer of jobs.ch (the same fields,
nesting and types); every company, title, address, text, link and id in it is invented.

| File | Structure it repeats | What it holds |
|---|---|---|
| `search-first-page.json` | the first page of `GET /api/v1/public/search`, answered 200: `start`, `rows`, `num_pages`, `current_page`, `total_hits` and `documents` | three postings of a search with 13 pages |
| `search-last-page.json` | the same answer for the last page | one posting |
| `search-without-place.json` | the same answer whose postings give no place | three postings: without `place`, with `"place": null` and with `"place": "null"` |
| `search-past-last-page.json` | the same answer for a page past the last one | no `documents` |
| `job-detail.json` | a posting of `GET /api/v1/public/search/job/<job_id>`, answered 200, with its text | the first posting of `search-first-page.json` |
| `job-not-found.json` | the body of that request for an unknown id, answered 404 | the error text with an invented id |
