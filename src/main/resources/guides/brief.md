# Company brief

A company of the batch needs a short brief when it has no short brief or its brief is `stale`, unless the pluses and minuses already put all its vacancies in the red band (`criteria.scoring`: the sum of their weights scaled with `lowest` and `highest` is below the yellow band's `from`) or all of them are rejected. A vacancy without `companyId` needs no brief.

- Search the web 2 to 4 times: what the company does, its size, layoffs, losses or restructuring in the last 12 months, the employer rating (kununu, Glassdoor) as a search result shows it. Do not open kununu or Glassdoor.
- The brief is plain text in short paragraphs and "- " lines, with no other markup (no bold, headings or links in brackets), 5 to 10 lines, in the user's language (`language`: `en` English, `de` German, `ru` Russian): business, size, red flags, rating. Every fact with its source and month. Say in the user's language where nothing was found, and that reviews were not checked when no rating showed up.
- The brief and the `fact` of its findings are in the user's language, not in that of the vacancies or the pages: retell what a page in another language says. The server refuses a brief clearly in another language.
- The brief is saved with `kind: "short"` before the ratings of its company, and the red flag minus is marked on its vacancies when the brief found a red flag younger than 12 months.
- `findings`: `redFlags` (fact, source URL, month `YYYY-MM`) for layoffs, losses or restructuring of the last 12 months, an empty list when there are none; `rating` when a search showed one; `interviewStyle` `leetcode` only with a source for algorithm rounds, `practical` when a source shows a practical process, otherwise leave it out.
- A company whose `interviewStyle` you set to `leetcode` is a suggestion for the user's watch list, with that source: the user decides.
