# Pictures of the README

Every picture here is taken from the running app on made-up data: the server of the end-to-end tests (`E2eServer`) with data of their own (`ReadmeData`: a search of a month, its days counted back from today), which cannot reach a host outside the machine. No company and no vacancy in them exists.

```sh
scripts/readme-images.sh              # all of them, a couple of minutes
scripts/readme-images.sh tour         # one scene: tour, onboarding or screens
```

It needs Chromium for Playwright (`cd ui && npx playwright install chromium`) and [ffmpeg](https://ffmpeg.org) (`brew install ffmpeg`); no test needs either. It is not part of the e2e tests and CI does not run it. Take the pictures again after a change of the look, look at each one, and commit them with the change.

| File | Scene | Shows |
|---|---|---|
| `tour-light.gif`, `tour-dark.gif` | `tour` | Digest, a vacancy filtered out, a vacancy shortlisted with the keyboard, one with a low score, an application marked as sent, Applied |
| `onboarding-light.gif`, `onboarding-dark.gif` | `onboarding` | the ten pages of the onboarding of a new installation |
| `rules-*.png`, `filtered-*.png`, `rated-*.png`, `prepare-*.png` | `screens` | close-ups for the table of the README, one function each: the hard rules, why a vacancy was filtered out, why it has its score, the CV against a vacancy |

## Drawn pictures

The banner, the picture of the five stages and the social preview are drawn, not taken from the app: SVG files made by [`scripts/readme-art/make.py`](../../scripts/readme-art/make.py) from the stage pictures of the UI and the font Host Grotesk, with the text turned into outlines, because GitHub shows an SVG without its fonts.

| File | Shows |
|---|---|
| `banner-light.svg`, `banner-dark.svg`, `banner-narrow-*.svg` | the logo, the name and the slogan; the narrow pair is for a phone |
| `pipeline-light.svg`, `pipeline-dark.svg`, `pipeline-narrow-*.svg` | the five stages with two or three words each; the narrow pair is a column for a phone |
| `country-ch.svg`, `country-es.svg`, `country-ru.svg` | the countries of the app, in the table of countries of the README; written by hand, not by the script |
| `social-preview.svg`, `social-preview.png` | the card GitHub shows when a link to the repository is shared, 1280 by 640; not used in the README |

```sh
python3 -m venv /tmp/art && /tmp/art/bin/pip install fonttools brotli uharfbuzz
/tmp/art/bin/python scripts/readme-art/make.py docs/images
```

The PNG of the social preview is made from its SVG with Chromium (for example a Playwright screenshot of the SVG at 1280 by 640) and uploaded by hand in the settings of the repository: General, Social preview.

## How the films are made

The scenes are in [`ui/readme/tour.mjs`](../../ui/readme/tour.mjs). A film is a list of states, not a video: each step takes a screenshot of the settled page and says how long it stays, and ffmpeg joins them with one palette per film. That keeps a 30-second GIF under a megabyte and its text sharp. The pointer and the key pressed are drawn into the page, because a screenshot has neither.

In the onboarding film two things differ from an installation: the address of the server in the command that connects the agent is written over with an installation's (`localhost:8731`), and the made-up site of the test server is hidden on the Sources page. The dates in the pictures are those of the day the script ran.

When a scene fails after a change of the UI, its step names the element it did not find: update the scene as a test would be updated.
