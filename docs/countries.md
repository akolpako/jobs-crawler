# Countries

The server is not tied to one country. A user chooses one or several in the onboarding, and everything that depends on a country comes from two places: a preset of the country and the adapters of its job sites.

| Country | Sites of the country | Sites of the whole world |
|---|---|---|
| Switzerland (`CH`) | jobs.ch, SwissDevJobs | LinkedIn |
| Spain (`ES`) | Tecnoempleo | LinkedIn |
| Russia (`RU`) | hh.ru | LinkedIn |

LinkedIn is blocked in Russia and has almost no vacancies for the country, so the vacancies come from hh.ru. Two things to know about it:

- **The [terms of hh.ru](https://hh.ru/terms) forbid automated collection.** The site is off, like every other; whether to switch it on is your decision and your responsibility. The server names itself in its requests and does not get around a refusal: when the site refuses or shows a check, the source stops as blocked.
- **It is searched in all of Russia or in one region.** Moscow, Saint Petersburg and most of the large regions are known by name, in Russian and in English; a town or any other region is refused when you enter it, with the advice to enter Russia.

## What a country brings

A file `src/main/resources/countries/<CC>.json`, named after the ISO 3166 code of the country:

| Field | Meaning |
|---|---|
| `code` | ISO 3166 alpha-2, the same as the file name |
| `zone` | IANA time zone, for a schedule whose browser gave none |
| `currency` | ISO 4217, of the sums the user writes |
| `languages` | ISO 639-1, the most spoken first |
| `searchWords` | search words the onboarding offers in those languages |
| `passWords` | words of the title filter in those languages |
| `levelFailWords` | words of a title that say a level the user may want to drop (internship, apprenticeship) |
| `firstFail` | those of `levelFailWords` chosen from the start |
| `companySuffixes` | every legal form of a company of the country, `Ltd` and `Inc` included: they are dropped before two company names are compared |
| `dedupLevelWords` | level words added to the defaults of the duplicate check |
| `dedupReferenceLabels` | labels of a reference number in a posting ("Ref.", "Referencia"), added to those defaults |

The file is read once, at start. A broken one stops the server with an error that names the file: an unknown field, a missing one, a code that is not the file's, a word repeated in a list.

The places of a country need no file. The regions of every country come from Unicode CLDR, with their names in English, German and French (and in Spanish for Spain, in Russian for Russia), and the cities of the world from GeoNames, both in the build; the towns of a country are downloaded from GeoNames when a user first chooses it; a vacancy abroad does not download them ([Places data](configuration.md#places-data)).

With several countries chosen, their presets are merged: the words and suffixes of all of them are offered, and a site of the whole world searches in each country.

## Adding a country

1. Write `src/main/resources/countries/<CC>.json`. Take the words from the job sites of the country themselves: how titles name a developer there, how an internship is called, which legal forms close a company name.
2. Run `mvn test -Dtest='CountryPreset*'`: the tests read every preset of the build.
3. Add a site of the country, or check that a site of the whole world finds vacancies there. A site declares its countries in `countries()` of its adapter; an empty set means the whole world. See [Adding a site](architecture.md#adding-a-site).
4. If the country names its regions in another language, add that language: the file of CLDR in `src/main/resources/places/cldr/` and a line in `COUNTRY_LANGUAGES` of `Regions.java`, as Spanish for Spain. Without it a region written in that language is not recognised. A country whose names are not in Latin script also needs a line in `LOCAL_SCRIPTS` of `GeoNamesTowns.java`, or its towns keep no name in its own script. Check that every town gets a region: where GeoNames numbers the regions apart from ISO 3166-2, as for Russia, `NUMBERED_APART` of `Regions.java` says which is which.
5. Start the server on an empty database and walk the onboarding with the new country chosen: its search words, title words and sites must show.

The onboarding, the settings and the UI need no change: they read the presets and the adapters.

A country added after the onboarding, in Settings → Places, gets its places, the file of its towns and the cards of its sites in Settings → Sources, but not the rest of its preset: its company suffixes and the words of the duplicate check are added to the settings by hand ([Places data](configuration.md#places-data)).
