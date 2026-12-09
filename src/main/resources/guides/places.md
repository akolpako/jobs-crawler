# Places

`places` lists spellings of a city as the sites wrote them (`raw`), each with an example vacancy (role, company, site). Answer each by its `key`, in exactly one way:

- A place of `knownPlaces`: `paths: [[{id}]]`. Look there first, by meaning, not only by letters: `Genf`, `Geneva` and `Genève` are one city, `Zurich` and `Zürich` too. A stored place is found by any of its names. Make a new place only when no known place fits.
- A new place: `paths` with one path of steps from the country down, `[{kind: country, code: CH}, {kind: region, code: CH-ZG, name: Zug}, {kind: city, name: Cham}]`, or from a known place down, `[{id: <id of CH-ZG>}, {kind: city, name: Cham}]`. The region is the first level of the country (canton, Land, state) with its ISO 3166-2 code; name each place as in the country itself (`Zürich`, `Genève`, `Luzern`, `Biel/Bienne`), the country by its ISO 3166 code only. A district (`Zürich-Oerlikon`) goes under its city.
- A spelling naming several places (`Bern, Luzern und Zürich`): one path per place in `paths`.
- A region or area named after its city (`Kanton Zug`, `Region Basel`, `Greater Zurich Area`, `Zürich Metropolitan Area`) is that city, not a new place. A region without such a city (`Vaud`, `Aargau`) is the region itself.
- A spelling that names only a country (`Switzerland`, `Schweiz`, `Switzerland (General)`, `Deutschland`) is that country: its id from `knownPlaces`, or a path with the country alone, `[{kind: country, code: CH}]`.
- Remote work only (`Remote`, `Work from home`): `remote: true`.
- Not sure where it is: `unsure: true`. Name a place only when you are sure.
- The name is in several regions or countries (`Buchs` in SG, AG and ZH; `Baden` in AG and Germany) and neither the spelling nor the example says which: `ambiguous: true`. A postal code, a canton letter pair (`Dättwil AG`), a province in brackets (`Getafe (Madrid)`) or the site's tail (`Rüti, Zurich, Switzerland`) does say which.
- Words around the place (`Stadt`, `/ hybrid`, `(General)`, a street, a postal code) are not part of the name.

The server checks codes and the order of kinds; a wrong path is dropped with the reason and the verdicts stand.
