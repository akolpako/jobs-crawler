<h1 align="center">
  <a href="docs/images/banner-light.svg#gh-light-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/banner-narrow-light.svg">
    <img src="docs/images/banner-light.svg" alt="jobs-crawler: keine Zeit mehr mit den falschen Stellen verschwenden" width="100%">
  </picture></a>
  <a href="docs/images/banner-dark.svg#gh-dark-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/banner-narrow-dark.svg">
    <img src="docs/images/banner-dark.svg" alt="jobs-crawler: keine Zeit mehr mit den falschen Stellen verschwenden" width="100%">
  </picture></a>
</h1>

<p align="center">
  <a href="README.md">English</a> ·
  <b>Deutsch</b> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.es.md">Español</a>
</p>

<p align="center">
  <b>Sammelt Stellen von Jobportalen, lässt sie von einer KI nach Ihren Kriterien bewerten und behält Ihre Bewerbungen im Blick.</b><br>
  Läuft auf Ihrem eigenen Rechner. Die KI ist Ihr eigener Agent oder Claude bzw. ein Modell von OpenAI oder Google mit Ihrem API-Schlüssel.
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache%202.0-blue" alt="Lizenz: Apache 2.0"></a>
  <a href="https://github.com/akolpako/jobs-crawler/actions/workflows/ci-queue.yml"><img src="https://github.com/akolpako/jobs-crawler/actions/workflows/ci-queue.yml/badge.svg?branch=main" alt="CI"></a>
  <a href="CHANGELOG.md"><img src="https://img.shields.io/github/v/tag/akolpako/jobs-crawler?label=version&color=blue" alt="Version"></a>
</p>

<p align="center">
  <a href="#installation">Installation</a> ·
  <a href="#ki-anbinden">KI anbinden</a> ·
  <a href="#so-funktioniert-es">So funktioniert es</a> ·
  <a href="#länder-und-jobportale">Länder und Jobportale</a> ·
  <a href="#einschränkungen">Einschränkungen</a> ·
  <a href="#aktualisierung">Aktualisierung</a> ·
  <a href="#ihre-daten">Ihre Daten</a> ·
  <a href="#dokumentation">Doku</a>
</p>

<p>
  <a href="docs/images/pipeline-light.svg#gh-light-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/pipeline-narrow-light.svg">
    <img src="docs/images/pipeline-light.svg" alt="Fünf Etappen: „Sammeln“ durchsucht Ihre Jobportale, bei „Bewerten“ gibt die KI jeder Stelle eine Punktzahl mit Begründung, in „Sichten“ wählen Sie aus oder lehnen ab, „Vorbereiten“ (optional) stimmt Ihren Lebenslauf ab, „Beworben“ hält die Antworten fest" width="100%">
  </picture></a>
  <a href="docs/images/pipeline-dark.svg#gh-dark-mode-only"><picture>
    <source media="(max-width: 600px)" srcset="docs/images/pipeline-narrow-dark.svg">
    <img src="docs/images/pipeline-dark.svg" alt="Fünf Etappen: „Sammeln“ durchsucht Ihre Jobportale, bei „Bewerten“ gibt die KI jeder Stelle eine Punktzahl mit Begründung, in „Sichten“ wählen Sie aus oder lehnen ab, „Vorbereiten“ (optional) stimmt Ihren Lebenslauf ab, „Beworben“ hält die Antworten fest" width="100%">
  </picture></a>
</p>

<a href="docs/images/tour-light.gif#gh-light-mode-only"><picture><img src="docs/images/tour-light.gif" alt="Ein Tag mit jobs-crawler: die Übersicht, eine aussortierte Stelle mit dem Zitat, das den Ausschlag gab, das Sichten der grünen Gruppe mit der Tastatur, eine als abgeschickt markierte Bewerbung" width="100%"></picture></a>
<a href="docs/images/tour-dark.gif#gh-dark-mode-only"><picture><img src="docs/images/tour-dark.gif" alt="Ein Tag mit jobs-crawler: die Übersicht, eine aussortierte Stelle mit dem Zitat, das den Ausschlag gab, das Sichten der grünen Gruppe mit der Tastatur, eine als abgeschickt markierte Bewerbung" width="100%"></picture></a>

<p align="center"><sub>Erfundene Daten: Die Firmen und Stellen auf diesen Bildern gibt es nicht.</sub></p>

## Installation

Sie brauchen [Docker](https://docs.docker.com/get-docker/) mit Compose sowie Git. Unter Windows führen Sie die Befehle in [WSL](https://learn.microsoft.com/windows/wsl/install) aus.

```sh
git clone https://github.com/akolpako/jobs-crawler.git
cd jobs-crawler
git checkout "$(git tag --sort=-v:refname | head -n 1)"
docker volume ls -q | grep -x jobs-crawler_mongo-data || docker compose up -d --build
```

Das holt die neueste Version und startet sie, sofern es auf diesem Rechner noch keine Kopie gibt. Der erste Build dauert einige Minuten. Öffnen Sie danach <http://localhost:8731>.

Erscheint nur `jobs-crawler_mongo-data`, wurde nichts gestartet: Eine zweite Kopie würde die Datenbank der ersten übernehmen. [Was Sie dann tun können](docs/configuration.md#a-copy-that-is-already-there).

> [!WARNING]
> Es gibt keinen Login. Wer den Port erreicht, kann alle Ihre Daten lesen und ändern, auch Ihren Lebenslauf, und über Ihren KI-Schlüssel Geld ausgeben. Die App lauscht nur auf `localhost`: Machen Sie ihren Port nicht in einem Netzwerk zugänglich. Mehr dazu in [SECURITY](SECURITY.md).

### Einrichten

Die App beginnt mit einem kurzen Onboarding. Auf den meisten Seiten können Sie die Vorgaben übernehmen, und alles lässt sich später in den Einstellungen ändern.

> [!IMPORTANT]
> Jedes Jobportal ist ausgeschaltet, bis Sie es einschalten. Manche Portale verbieten in ihren Nutzungsbedingungen den automatisierten Zugriff: Lesen Sie diese zuerst.

1. **Was Sie suchen:** Ihre Länder, ein bis fünf Suchwörter und die Wörter, die ein Stellentitel enthalten muss oder nicht enthalten darf.
2. **Was Ihnen wichtig ist:** harte Regeln, die eine Stelle aussortieren, und Plus- und Minuspunkte mit Gewichten, aus denen sich die Punktzahl der übrigen ergibt.
3. **Wo gesucht wird:** Schalten Sie die gewünschten Jobportale ein.
4. **Wer bewertet:** Ihr Agent oder Ihr API-Schlüssel, siehe [KI anbinden](#ki-anbinden).

<details>
<summary><b>Das Onboarding ansehen</b> (30 Sekunden)</summary>
<br>
<a href="docs/images/onboarding-light.gif#gh-light-mode-only"><picture><img src="docs/images/onboarding-light.gif" alt="Die zehn Seiten des Onboardings: Sprache, Land, Suchwörter, Titelfilter, harte Regeln, Plus und Minus, Quellen, Bewertung, Lebenslauf und eine Zusammenfassung" width="100%"></picture></a>
<a href="docs/images/onboarding-dark.gif#gh-dark-mode-only"><picture><img src="docs/images/onboarding-dark.gif" alt="Die zehn Seiten des Onboardings: Sprache, Land, Suchwörter, Titelfilter, harte Regeln, Plus und Minus, Quellen, Bewertung, Lebenslauf und eine Zusammenfassung" width="100%"></picture></a>
</details>

Drücken Sie dann die Starttaste bei **Sammeln**. Damit die Stellen bewertet werden, binden Sie eine KI an.

### Oder einen KI-Agenten machen lassen

Geben Sie Claude Code oder einem anderen Coding-Agenten mit Terminal den Prompt aus [Installation mit einem Agenten](docs/install-with-an-agent.md). Er installiert die App, fragt, was Sie suchen, und speichert die Konfiguration, sobald Sie zustimmen. Die Jobportale einzuschalten bleibt Ihnen überlassen.

## KI anbinden

Das Sammeln braucht keine KI, das Bewerten schon. Nutzen Sie Ihren Agenten, Ihren API-Schlüssel oder beides.

| | Ihr Agent | Ihr API-Schlüssel |
|---|---|---|
| **Sie brauchen** | [Claude Code](https://claude.com/claude-code) oder einen anderen Agenten, der MCP spricht | einen API-Schlüssel von Anthropic, OpenAI oder Google |
| **Sie zahlen** | über das Abo Ihres Agenten | pro Token; mit einem Geldlimit pro Lauf, wenn Sie eines setzen |
| **Sie starten** | im Chat: `/jobs run` in Claude Code | mit der Starttaste bei „Bewerten“ |

### Der Skill /jobs

Der Skill ist für Claude Code geschrieben. Installieren Sie ihn aus dem Hauptverzeichnis dieses Repositorys:

```sh
mkdir -p ~/.claude/skills ~/.claude/agents
ln -sfn "$PWD/claude/skills/jobs" ~/.claude/skills/jobs
ln -sf "$PWD"/claude/agents/jobs-*.md ~/.claude/agents/
```

Legen Sie in dem Ordner, in dem Sie Claude Code starten, eine `.mcp.json` an:

```json
{"mcpServers": {"jobs": {"type": "http", "url": "http://localhost:8731/mcp"}}}
```

Jetzt sammelt und bewertet `/jobs run` und berichtet Ihnen das Ergebnis. [Alle Befehle und die Einrichtung unter Windows](docs/skill.md). Ein anderer Agent verbindet sich mit derselben Adresse und erhält dieselben [MCP-Tools](docs/mcp.md), aber ohne den Skill.

### Ihr API-Schlüssel

Tragen Sie den Schlüssel unter Einstellungen → KI ein und, wenn Sie möchten, ein Geldlimit pro Lauf, und speichern Sie dann die vorgeschlagenen Modelle; der erste Lauf kostet am meisten, weil zu jeder Firma ein Firmenprofil entsteht. Die Bewertung startet nur auf Knopfdruck. [Was an den Anbieter gesendet wird](docs/ai.md).

| Anbieter | Sie brauchen | Getestet |
|---|---|---|
| Anthropic | einen API-Schlüssel von Anthropic | mit dem echten Dienst |
| OpenAI | einen API-Schlüssel von OpenAI | noch nicht mit der echten API, nur mit erfundenen Antworten nach deren Dokumentation; [öffnen Sie ein Issue](https://github.com/akolpako/jobs-crawler/issues/new/choose), wenn etwas nicht funktioniert |
| Google Gemini | einen API-Schlüssel für Gemini | Filtern und Bewerten der Stellen mit der echten API; alles andere nur mit erfundenen Antworten nach deren Dokumentation; [öffnen Sie ein Issue](https://github.com/akolpako/jobs-crawler/issues/new/choose), wenn etwas nicht funktioniert |

Ohne API-Schlüssel übernimmt der [/jobs-Skill](#der-skill-jobs) von Claude Code die KI-Aufgaben.

> [!NOTE]
> Sind Schlüssel und Modelle gespeichert, starten die Tipps zu Ihrem Lebenslauf nach dem Hochladen von selbst: Dabei geht sein Text an den Anbieter des Modells (Anthropic, OpenAI oder Google), und das kostet Geld. Wenn Sie das nicht wollen, stellen Sie vor dem Hochladen *Lebenslauf-Check* unter Einstellungen → KI auf *Aus* und speichern Sie.

## So funktioniert es

1. **Sammeln.** Der Server durchsucht Ihre Jobportale, nach Zeitplan oder auf Knopfdruck. Er sortiert unpassende Titel aus und führt Duplikate zusammen.
2. **Bewerten.** Die KI wendet Ihre harten Regeln an und vergibt Plus- und Minuspunkte. Der Server errechnet daraus eine Punktzahl von 0 bis 100 und die Gruppe: Grün, Gelb oder Rot.
3. **Sichten.** Sie sehen jede Stelle mit der Begründung ihrer Punktzahl und einem Firmenprofil und wählen sie aus oder lehnen sie ab.
4. **Vorbereiten** (optional). Die App zeigt, wie ein Bewerbermanagementsystem (ATS) Ihren Lebenslauf liest und welche Wörter der Stelle darin fehlen. Die KI kann Tipps ergänzen. Die Bewerbung schicken Sie selbst ab.
5. **Beworben.** Sie halten die Antworten in einem Verlauf fest. Nach 14 stillen Tagen erinnert die App Sie ans Nachfassen.

Ist der Zeitplan eingeschaltet und hat der Server mehr als einen Tag verpasst, [sammelt er gleich nach dem Start](docs/api.md).

<table>
  <tr>
    <td width="50%"><a href="docs/images/rules-light.png#gh-light-mode-only"><img src="docs/images/rules-light.png" alt="Einstellungen, Kriterien: die harten Regeln, jeweils mit der Angabe, wann eine Stelle abgelehnt wird und wann sie unklar bleibt"></a><a href="docs/images/rules-dark.png#gh-dark-mode-only"><img src="docs/images/rules-dark.png" alt="Einstellungen, Kriterien: die harten Regeln, jeweils mit der Angabe, wann eine Stelle abgelehnt wird und wann sie unklar bleibt"></a><br><b>Ihre Regeln.</b> Was eine Stelle ausschließt, in Ihren Worten.</td>
    <td width="50%"><a href="docs/images/filtered-light.png#gh-light-mode-only"><img src="docs/images/filtered-light.png" alt="Bewerten, Aussortiert: eine Stelle, die wegen ihrer Stufe und ihrer Sprache aussortiert wurde, mit den beiden Zitaten"></a><a href="docs/images/filtered-dark.png#gh-dark-mode-only"><img src="docs/images/filtered-dark.png" alt="Bewerten, Aussortiert: eine Stelle, die wegen ihrer Stufe und ihrer Sprache aussortiert wurde, mit den beiden Zitaten"></a><br><b>Aussortiert, mit Zitat.</b> Die Worte der Stelle, die gegen eine Regel verstoßen.</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/images/rated-light.png#gh-light-mode-only"><img src="docs/images/rated-light.png" alt="Sichten: eine Stelle mit der Punktzahl 95, ihren Pluspunkten, Gehalt, Ort und den Knöpfen „Auswählen“ und „Ablehnen“"></a><a href="docs/images/rated-dark.png#gh-dark-mode-only"><img src="docs/images/rated-dark.png" alt="Sichten: eine Stelle mit der Punktzahl 95, ihren Pluspunkten, Gehalt, Ort und den Knöpfen „Auswählen“ und „Ablehnen“"></a><br><b>Eine Punktzahl mit Begründung.</b> Auswählen oder ablehnen mit einer Taste.</td>
    <td width="50%"><a href="docs/images/prepare-light.png#gh-light-mode-only"><img src="docs/images/prepare-light.png" alt="Vorbereiten: welche Fachwörter einer Stelle im Lebenslauf stehen und welche fehlen"></a><a href="docs/images/prepare-dark.png#gh-dark-mode-only"><img src="docs/images/prepare-dark.png" alt="Vorbereiten: welche Fachwörter einer Stelle im Lebenslauf stehen und welche fehlen"></a><br><b>Ihr Lebenslauf im Abgleich mit der Stelle.</b> Welche Wörter er enthält und welche ihm fehlen.</td>
  </tr>
</table>

Die Oberfläche gibt es auf Englisch, Deutsch und Russisch, mit hellem und dunklem Design, und sie passt auch aufs Handy.

## Länder und Jobportale

| Land | Jobportale |
|---|---|
| <img src="docs/images/country-ch.svg" width="20" height="15" alt=""> Schweiz | jobs.ch, SwissDevJobs, LinkedIn |
| <img src="docs/images/country-es.svg" width="20" height="15" alt=""> Spanien | Tecnoempleo, LinkedIn |
| <img src="docs/images/country-ru.svg" width="20" height="15" alt=""> Russland | hh.ru, LinkedIn |

Die [Nutzungsbedingungen von hh.ru](https://hh.ru/terms) verbieten das automatisierte Sammeln: Ob Sie die Website einschalten, entscheiden Sie. LinkedIn ist in Russland gesperrt und hat fast keine Stellen für das Land.

Weitere Länder folgen. [So fügen Sie ein Land oder ein Jobportal hinzu](docs/countries.md).

## Einschränkungen

- Für eine einzelne Person gemacht: Es gibt keinen Login, und die App lauscht nur auf `localhost`.
- Sie bewirbt sich nie für Sie und schreibt niemandem in Ihrem Namen.

## Aktualisierung

Im Ordner `jobs-crawler`, während die App läuft. Die erste Zeile sichert die Datenbank:

```sh
scripts/backup.sh ~/backups/jobs
git fetch --tags
git checkout "$(git tag --sort=-v:refname | head -n 1)"
docker compose up -d --build
```

Der Server aktualisiert die Datenbank beim Start von selbst. Zurück geht es nur über [die Sicherung](docs/configuration.md#backup-and-restore). Wenn Sie den Skill /jobs kopiert statt verlinkt haben, kopieren Sie ihn erneut ([Anleitung](docs/skill.md)). Was sich geändert hat und ob Sie etwas tun müssen: [CHANGELOG](CHANGELOG.md).

## Ihre Daten

Alles wird in der MongoDB auf Ihrem Rechner gespeichert. Das hier verlässt ihn:

- **An die KI** (Ihren Agenten oder Anthropic, OpenAI bzw. Google mit Ihrem Schlüssel): die Stellen und Ihre Kriterien. Der Text Ihres Lebenslaufs geht nur für die Tipps dazu dorthin; mit [Ihrem API-Schlüssel](#ihr-api-schlüssel) starten sie beim Hochladen.
- **An die Websuche der KI:** die Namen der Firmen, für deren Firmenprofile.
- **An die Jobportale, die Sie eingeschaltet haben:** Ihre Suchwörter und Orte.
- **An die Websites der Arbeitgeber:** Anfragen nach der Seite einer Stelle, deren Text das Jobportal nicht vollständig liefert.
- **Downloads:** Firmenlogos, von den Jobportalen und den Websites der Firmen, und die Orte Ihrer Länder von geonames.org.

## Dokumentation

| Nutzen | Weiterentwickeln |
|---|---|
| [Konfiguration](docs/configuration.md): Ports, Sicherung, Export und Import | [Mitwirken](CONTRIBUTING.md) |
| [Der Skill /jobs](docs/skill.md) und [MCP](docs/mcp.md) | [Entwicklung](docs/development.md) und [Architektur](docs/architecture.md) |
| [Bewertung mit API-Schlüssel und der Lebenslauf](docs/ai.md) | [REST-API](docs/api.md) |

Einen Fehler gefunden, oder ein Jobportal funktioniert nicht mehr? [Eröffnen Sie ein Issue](https://github.com/akolpako/jobs-crawler/issues/new/choose), ohne Stellentexte und ohne personenbezogene Daten.

## Haftungsausschluss

jobs-crawler ist ein unabhängiges Open-Source-Projekt, entstanden für die eigene Stellensuche einer einzelnen Person.

- **Keine Verbindung.** Das Projekt ist mit LinkedIn, JobCloud (jobs.ch), SwissDevJobs, Cyberempleo S.L. (Tecnoempleo) und HeadHunter (hh.ru) nicht verbunden und von ihnen weder autorisiert noch unterstützt; ihre Namen sind Marken der jeweiligen Inhaber.
- **Ihre Verantwortung.** Jede Quelle ist ausgeschaltet, bis Sie sie einschalten. Für die Einhaltung der Nutzungsbedingungen der Jobportale und der Gesetze Ihres Landes sind allein Sie verantwortlich.
- **Ihr eigener Gebrauch.** Was das Tool sammelt, bleibt auf Ihrem Rechner und ist weder zur Wiederveröffentlichung noch zum Weiterverkauf bestimmt.
- **Keine Gewährleistung.** Siehe [LICENSE](LICENSE).

Wenn Sie eines dieser Jobportale betreiben und möchten, dass es entfernt wird, eröffnen Sie ein Issue.

## Lizenz

Apache-2.0, siehe [LICENSE](LICENSE) und [NOTICE](NOTICE). Die Ortsdaten und die Schriften behalten ihre eigenen Lizenzen, die in `NOTICE` genannt sind.
