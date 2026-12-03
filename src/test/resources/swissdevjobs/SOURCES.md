# swissdevjobs responses

Made up, not taken from the site. Each file repeats the structure of a JSON answer of swissdevjobs (the same fields,
nesting and types); every company, title, address, text, link, logo name and id in it is invented.

| File | Structure it repeats | What it holds |
|---|---|---|
| `jobs-light.json` | the list of `/api/jobsLight`, answered 200, cut down to five entries | two entries with `techCategory` Java, one with Java only in `technologies`, two without Java (one of them with `deactivatedOn` in the past, still listed) |
| `job-open.json` | a posting of `/api/jobWithUrl/<jobUrl>`, answered 200: `isDisabledOrOutdated: false`, plain-text `description`, `requirementsMustTextArea`, `requirementsNiceTextArea`, `responsibilitiesTextArea` | the first entry of `jobs-light.json` with its text |
| `job-closed.json` | the same answer for a posting no longer in the list: `isDisabledOrOutdated: true`, `deactivatedOn` in the past, the text still present | a posting that is not in `jobs-light.json` |

For an unknown `jobUrl` the site answers 404 with the `text/plain` body `Not Found`; the tests build that answer
themselves.
