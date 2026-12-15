# Pairs of vacancies

`sample-pairs.json` is made up: every company, title, place and text in it is invented.

- `pairs` with both sides inline, in the export format `PairsRunTest` reads: an exact repost across two sites, a pair
  with one sentence changed and a pair of different jobs, with three places.
- `vacancies`, read by `DuplicateRecheckServiceTest` by id: two pairs of one jobs.ch and one swissdevjobs posting in
  one city. The Solothurn pair are two different jobs of two companies whose texts share almost nothing; the Bern pair
  is one job posted on both sites, the same text with another closing line and the site's facts added.

## The regression on real pairs

`DuplicateRegressionTest` runs the rules of duplicates over labelled pairs of real vacancies and fails when a verdict
does not fit the answer, unless the pair records that error as known. Real vacancies stay out of git: the file lives
at `local/dedup/pairs.json` on the owner's machine (`local/` is ignored), and the test runs only when its path is
given (docs/development.md). Its format:

- `threshold` and `places` as in the export; `vacancies` with `id`, `site`, `role`, `text`, `city`, `spelling`
  (the stored spelling of the city with the places it means), `company` and `posted`;
- `pairs` by id: `vacancy` (the one whose text came later), `candidate`, `candidateSeen` (whether the search of the
  vacancy's site saw the candidate in the run that found the vacancy), `candidateStatus`, `answer`, `by`, `known`.

Answers: `same` (one vacancy, on two sites or posted again), `sibling` (the same position at the same company,
another opening), `different`, `unsure` (only checks that the rules do not merge them). `by` is `judge` (a blind
model judge, two readings in two orders, quotes from both texts behind every answer) or `user` (the judge's answer
confirmed). `known` names the error the rules make on the pair today: `missed_merge` (one vacancy only linked as
doubtful), `missed` (one vacancy left without a link), `missed_link` (a sibling left without a link). A change of
the rules that fixes one of them fails the test as well: the pair then gets a new `known`, or none.
