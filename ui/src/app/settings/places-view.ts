import { HeldBy, Place, PlaceEntry, PlaceKind, Spelling, SpellingCount, Towns } from '../api/place';
import { cityOfRegion, fold, optionsOf, PlaceOption } from '../shared/place-dialog/place-options';
import { Question } from '../shared/confirm/question';
import { StatusKind } from '../shared/status-icon/status-icon';

/** "a", "a and b", "a, b and c". */
function listed(words: readonly string[]): string {
  return words.length < 2
    ? words.join('')
    : `${words.slice(0, -1).join(', ')} and ${words[words.length - 1]}`;
}

const DAY = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' });
/** What each kind of place can stand in. */
const PARENT_KINDS: Record<PlaceKind, readonly PlaceKind[]> = {
  country: [],
  region: ['country'],
  city: ['country', 'region'],
  district: ['city'],
};

/** A spelling of a place in its details. */
export interface SpellingLine {
  readonly key: string;
  readonly raw: string;
  /** The other places of a spelling naming several: "with Bern and Luzern"; empty for one place. */
  readonly note: string;
  /** Who marked it and when: "agent, 14 Nov". */
  readonly marked: string;
}

/** Where the file of a country's towns stands, in words. */
export interface TownsLine {
  readonly icon: StatusKind;
  readonly text: string;
  /** The full sentence for the tooltip; empty when the text says it all. */
  readonly title: string;
  /** `Update` for a file downloaded, `Retry` for one that failed; `null` while it downloads. */
  readonly action: 'Update' | 'Retry' | null;
}

/**
 * A line of All places. A region with a city of its name in it is one line, the city's: `place` is the city and
 * `region` the region, whose code the line shows.
 */
export interface PlaceLine {
  /** The id of `place`. */
  readonly id: string;
  readonly place: Place;
  /** The region this line stands for as well; `null` for a line of one place. */
  readonly region: Place | null;
  /** `country`, `region`, `city`, `district` or `city and region`. */
  readonly kind: string;
  /** Its kind and, unless it stands right in the country, the place it stands in: `city · Zug`. */
  readonly what: string;
  /** The code of the place, or of the region the line stands for; `null` without one. */
  readonly code: string | null;
  /** The id of the country it is in; its own for a country. */
  readonly countryId: string;
  /** "Looks like Cham in Zug" for a possible duplicate; empty otherwise. */
  readonly looksLike: string;
  /** What it stands in, from the nearest up: "ZH · CH"; empty for a country. */
  readonly path: string;
  /** "created by the agent on 14 Nov". */
  readonly created: string;
  readonly spellings: readonly SpellingLine[];
  /** Why it cannot be deleted, after its name: "cannot be deleted: it has vacancies"; empty when nothing holds it. */
  readonly holds: string;
  /** Only for a country. */
  readonly towns: TownsLine | null;
}

/** A country and its places, one flat list by name. */
export interface CountryGroup {
  readonly country: PlaceLine;
  readonly lines: readonly PlaceLine[];
}

/** A place that looks like an older one, both with what they stand in. */
export interface DuplicatePair {
  readonly fresh: PlaceEntry;
  readonly old: PlaceEntry;
  /** "in Switzerland". */
  readonly freshWords: string;
  readonly oldWords: string;
  /** "Cham, Zug": the older place with what it stands in. */
  readonly oldName: string;
}

/** A spelling the agent could not mark, with what the user chose for it in this visit. */
export interface UnrecognisedRow {
  readonly key: string;
  readonly raw: string;
  /** "For example: Senior Java Consultant, Tannwald IT Services AG"; empty without a vacancy. */
  readonly example: string;
  /** The names of the chosen places, or `Remote`; empty while not set. */
  readonly places: readonly string[];
  readonly placeIds: readonly string[];
  readonly remote: boolean;
}

function who(by: string): string {
  return by === 'user' ? 'you' : by;
}

/** A step of the path above a place: a city by its name, a region or a country by its short code. */
function pathStep(place: Place): string {
  return place.code === null ? place.name : (place.code.split('-').pop() ?? place.code);
}

function spellingLine(spelling: Spelling, place: Place, byId: Map<string, Place>): SpellingLine {
  const others = spelling.placeIds
    .filter((id) => id !== place.id)
    .map((id) => byId.get(id)?.name)
    .filter((name) => name !== undefined);
  return {
    key: spelling.key,
    raw: spelling.raw,
    note: others.length > 0 ? `with ${listed(others)}` : '',
    marked: `${who(spelling.by)}, ${DAY.format(new Date(spelling.at))}`,
  };
}

/** What holds a place, in words: "cannot be deleted: it has vacancies and is used by a location of LinkedIn". */
export function holdsWords(held: HeldBy): string {
  const has = [
    held.vacancies ? 'vacancies' : '',
    held.spellings ? 'spellings' : '',
    held.places ? 'places in it' : '',
  ].filter(Boolean);
  const used = held.sources.length > 0 ? `is used by a location of ${listed(held.sources)}` : '';
  if (has.length === 0) return used;
  return `cannot be deleted: it has ${listed(has)}${used ? ` and ${used}` : ''}`;
}

/** Where the file of a country's towns stands, in words with its action. */
export function townsLine(towns: Towns, country: string): TownsLine {
  const day = DAY.format(new Date(towns.at));
  switch (towns.state) {
    case 'ready': {
      const count = (towns.count ?? 0).toLocaleString('en').replace(/,/g, ' ');
      return {
        icon: 'ok',
        text: `${count} towns · downloaded ${day}`,
        title: `${count} towns of ${country} are known, downloaded ${day}`,
        action: 'Update',
      };
    }
    case 'loading':
      return {
        icon: 'run',
        text: 'Downloading its towns… Until then only its larger cities are found.',
        title: '',
        action: null,
      };
    case 'failed':
      return {
        icon: 'fail',
        text: `Its towns were not downloaded: ${towns.reason ?? 'no reason given'}. Only its larger cities are found.`,
        title: '',
        action: 'Retry',
      };
  }
}

/**
 * The lines of All places: each place once, a region with a city of its name as the city's line. A line says its
 * kind and, unless it stands right in the country, the place it stands in.
 */
export function placeLines(entries: readonly PlaceEntry[]): PlaceLine[] {
  const byId = new Map(entries.map((entry) => [entry.place.id, entry.place]));
  return entries
    .filter((entry) => !cityOfRegion(entry, entries))
    .map((entry) => placeLine(entry, regionNamedLike(entry, entries), byId));
}

/** The region a city is named like, which its line stands for too. */
function regionNamedLike(entry: PlaceEntry, entries: readonly PlaceEntry[]): Place | null {
  const parent = entries.find((it) => it.place.id === entry.place.parentId);
  return parent && cityOfRegion(parent, entries) === entry ? parent.place : null;
}

function placeLine(entry: PlaceEntry, region: Place | null, byId: Map<string, Place>): PlaceLine {
  const { place } = entry;
  const at = up(region ?? place, byId);
  const kind = region ? 'city and region' : place.kind;
  const likeness = place.possibleDuplicateOf ? byId.get(place.possibleDuplicateOf) : undefined;
  return {
    id: place.id,
    place,
    region,
    kind,
    what: at && at.kind !== 'country' ? `${kind} · ${at.name}` : kind,
    code: region ? region.code : place.code,
    countryId: countryOf(place, byId).id,
    looksLike: likeness ? `Looks like ${nameWithParent(likeness, byId)}` : '',
    path: pathAbove(place, byId),
    created: `created by ${place.by === 'user' ? 'you' : `the ${place.by}`} on ${DAY.format(new Date(place.createdAt))}`,
    spellings: entry.spellings.map((spelling) => spellingLine(spelling, place, byId)),
    holds: holdsWords(entry.heldBy),
    towns: entry.towns ? townsLine(entry.towns, place.name) : null,
  };
}

function up(place: Place, byId: Map<string, Place>): Place | undefined {
  return place.parentId === null ? undefined : byId.get(place.parentId);
}

function countryOf(place: Place, byId: Map<string, Place>): Place {
  let current = place;
  for (let parent = up(current, byId); parent; parent = up(current, byId)) current = parent;
  return current;
}

/**
 * The lines by country, countries by name, each country's places one flat list by name. A search keeps the lines
 * whose name, code or spelling has the text, and the lines of their countries.
 */
export function countryGroups(lines: readonly PlaceLine[], search: string): CountryGroup[] {
  const text = fold(search);
  const hit = (line: PlaceLine) =>
    !text ||
    [line.place.name, line.code ?? '', ...line.spellings.map((spelling) => spelling.raw)].some(
      (word) => fold(word).includes(text),
    );
  const byName = (a: PlaceLine, b: PlaceLine) =>
    fold(a.place.name).localeCompare(fold(b.place.name)) || a.what.localeCompare(b.what);
  const heads = lines.filter((line) => line.id === line.countryId).sort(byName);
  return heads.flatMap((country) => {
    const inside = lines
      .filter((line) => line.countryId === country.id && line !== country && hit(line))
      .sort(byName);
    return hit(country) || inside.length > 0 ? [{ country, lines: inside }] : [];
  });
}

function pathAbove(place: Place, byId: Map<string, Place>): string {
  const steps: string[] = [];
  let parent = up(place, byId);
  while (parent && steps.length < 4) {
    steps.push(pathStep(parent));
    parent = up(parent, byId);
  }
  return steps.join(' · ');
}

function nameWithParent(place: Place, byId: Map<string, Place>): string {
  const parent = up(place, byId);
  return parent ? `${place.name} in ${parent.name}` : place.name;
}

/** The line that shows place `id`: its own, or the line of the city a region is shown with. */
export function lineOf(lines: readonly PlaceLine[], id: string | undefined): PlaceLine | null {
  if (!id) return null;
  return lines.find((line) => line.id === id || line.region?.id === id) ?? null;
}

/** Asked before the mark of a spelling is removed. */
export function spellingRemovalQuestion(raw: string): Question {
  return {
    title: `Remove the spelling “${raw}”?`,
    text: 'Its vacancies become unrecognised again and the spelling waits for the agent, who marks it at the next evaluation.',
    confirm: 'Remove',
  };
}

/** The question before a place is deleted: what goes with it and what stays. */
export function deleteQuestion(
  line: PlaceLine,
  entries: readonly PlaceEntry[],
): { title: string; text: string } {
  const byId = new Map(entries.map((entry) => [entry.place.id, entry.place]));
  const { place, region } = line;
  const country = byId.get(line.countryId);
  const parent = up(region ?? place, byId);
  const staying = [
    ...new Set([parent, country].filter((it) => it !== undefined).map((it) => it.name)),
  ];
  const stays =
    place.kind === 'country'
      ? ' The towns downloaded for it go with it.'
      : ` ${listed(staying)} ${staying.length === 1 ? 'stays' : 'stay'}.`;
  return {
    title: `Delete ${place.name}?`,
    text: `${place.name} has no vacancies, no spellings and no places in it.${region ? ` The city and its region (${region.code}) go together.` : ''}${stays} This cannot be taken back.`,
  };
}

/** The places marked as possibly the same as another stored place, by name. */
export function duplicatePairs(entries: readonly PlaceEntry[]): DuplicatePair[] {
  const byId = new Map(entries.map((entry) => [entry.place.id, entry]));
  const places = new Map(entries.map((entry) => [entry.place.id, entry.place]));
  const where = (entry: PlaceEntry) => {
    const parent = up(entry.place, places);
    return parent ? `in ${parent.name}` : '';
  };
  return entries
    .flatMap((fresh) => {
      const old = fresh.place.possibleDuplicateOf
        ? byId.get(fresh.place.possibleDuplicateOf)
        : undefined;
      if (!old) return [];
      const parent = up(old.place, places);
      return [
        {
          fresh,
          old,
          freshWords: where(fresh),
          oldWords: where(old),
          oldName: parent ? `${old.place.name}, ${parent.name}` : old.place.name,
        },
      ];
    })
    .sort((a, b) => a.fresh.place.name.localeCompare(b.fresh.place.name));
}

/**
 * The spellings waiting for the user as rows. One marked in this visit (`marked`, by key) stays with its places:
 * the list is read once, so the row does not jump away under the user.
 */
export function unrecognisedRows(
  waiting: readonly SpellingCount[],
  marked: Readonly<Record<string, Spelling>>,
  entries: readonly PlaceEntry[],
): UnrecognisedRow[] {
  const names = new Map(entries.map((entry) => [entry.place.id, entry.place.name]));
  return waiting.map(({ spelling, example }) => {
    const now = marked[spelling.key] ?? spelling;
    const remote = now.state === 'remote';
    return {
      key: spelling.key,
      raw: spelling.raw,
      example: example
        ? `For example: ${example.role}${example.company ? `, ${example.company}` : ''}`
        : '',
      places: remote ? ['Remote'] : now.placeIds.map((id) => names.get(id) ?? 'A place'),
      placeIds: now.placeIds,
      remote,
    };
  });
}

/** Where `line` can move: the stored places its kind can stand in, without the one it stands in now. */
export function moveTargets(line: PlaceLine, entries: readonly PlaceEntry[]): PlaceOption[] {
  return optionsOf(
    entries.filter(
      ({ place }) =>
        PARENT_KINDS[line.place.kind].includes(place.kind) && place.id !== line.place.parentId,
    ),
    entries,
  );
}

/** What `line` can be merged into: the other stored places of its kind. */
export function mergeTargets(line: PlaceLine, entries: readonly PlaceEntry[]): PlaceOption[] {
  return optionsOf(
    entries.filter(({ place }) => place.id !== line.id && place.kind === line.place.kind),
    entries,
  );
}
