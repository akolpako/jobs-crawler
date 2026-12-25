import {
  afterNextRender,
  afterRenderEffect,
  Component,
  computed,
  DestroyRef,
  DOCUMENT,
  ElementRef,
  inject,
  input,
  model,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import {
  FoundPlace,
  PathStep,
  PlaceKind,
  PlaceQuery,
  PlaceSearch,
  PlaceStep,
} from '../../api/place';
import {
  addsText,
  fold,
  foundHint,
  ownText,
  PlaceWords,
  PlaceOption,
  StandsIn,
  townsText,
} from './place-options';
import { I18n } from '../../i18n/i18n';
import { searchInCountryNames } from '../place/country-names';
import { WriteControl } from '../writes';

/** What is ticked in the dialog: places, or remote work or no place at all instead of them. */
export interface PlaceChoice {
  readonly placeIds: readonly string[];
  readonly remote: boolean;
  readonly noPlace: boolean;
}

/** Nothing ticked. */
export const NOTHING_CHOSEN: PlaceChoice = { placeIds: [], remote: false, noPlace: false };

/** A place the dialog asks the page to store: the path and what the page says once it is stored. */
export interface PlaceToStore {
  readonly path: readonly PathStep[];
  /** "Added Mägenwil and, above it, Aargau (CH-AG)." */
  readonly added: string;
}

/** A line of the list: something to take, or a note. */
interface Line {
  readonly id: string;
  readonly name: string;
  /** The other name it was found by. */
  readonly aka?: string | null;
  readonly hint?: string | null;
  readonly ticked?: boolean;
  /** The heading above it. */
  readonly cap?: string;
  /** What a click does, said under the list while the line is active. */
  readonly say: string;
  readonly kind: 'remote' | 'no-place' | 'known' | 'found' | 'create' | 'note';
  readonly found?: FoundPlace;
  readonly option?: PlaceOption;
}

/** The form of a place of one's own: a city or a district and where it stands. */
interface OwnPlace {
  readonly name: string;
  readonly kind: 'city' | 'district';
  readonly text: string;
  readonly at: StandsIn | null;
}

const ALL: readonly PlaceKind[] = [];
const IN_CITY: readonly PlaceKind[] = ['country', 'region'];
const IN_DISTRICT: readonly PlaceKind[] = ['city'];

/**
 * The place dialog, modal, with one search for every way to name a place. It lists the places there are by name,
 * the ticked ones first; once something is typed, the countries, regions and cities the server knows beyond them
 * (`found`, the answer to `query`) under "Not in your places yet", and "+ Create “…” as a new place…", whose form
 * (name, City or District, Stands in by the same search) replaces the list. With `multi` a click ticks and Save
 * takes all, Remote and No place (`spelling`) each standing instead of places; without it a click picks one. With
 * `add` nothing is ticked: a place there is is picked, a new one stored. A click on a place the server knows asks the page to store
 * it (`create`); the page ticks, picks or opens it. A change of the text makes the first line active (where places
 * are ticked or picked, the first one the server knows); arrows move it from the search, Enter takes it.
 * The dialog loads and stores nothing; `Esc` and Cancel ask to close and the focus goes back where it was.
 */
@Component({
  selector: 'app-place-dialog',
  template: `
    <dialog #dialog aria-labelledby="place-dialog-title" (cancel)="cancel($event)">
      <h2 id="place-dialog-title">{{ title() }}</h2>
      @if (own(); as form) {
        <div class="edit" role="group" [attr.aria-label]="t().shared.placeDialog.own">
          <div class="ownplace">
            <label class="fg"
              ><span>{{ t().shared.placeDialog.name }}</span
              ><input
                #nameField
                class="f"
                spellcheck="false"
                [value]="form.name"
                (input)="changeOwn({ name: nameField.value })"
            /></label>
            <div class="fg">
              <span id="place-dialog-kind">{{ t().shared.placeDialog.kind }}</span>
              <div class="seg" role="group" aria-labelledby="place-dialog-kind">
                <button
                  type="button"
                  [attr.aria-pressed]="form.kind === 'city'"
                  (click)="ownKind('city')"
                >
                  {{ t().shared.placeDialog.city }}
                </button>
                <button
                  type="button"
                  [attr.aria-pressed]="form.kind === 'district'"
                  (click)="ownKind('district')"
                >
                  {{ t().shared.placeDialog.district }}
                </button>
              </div>
            </div>
          </div>
          <div class="fg">
            <span id="place-dialog-in">{{ t().shared.placeDialog.standsIn }}</span>
            @if (form.at; as at) {
              <div class="chosen-in">
                <span
                  >{{ atName(at) }}<span class="hint">{{ atHint(at) }}</span></span
                >
                <button type="button" class="btn small" (click)="changeOwn({ at: null })">
                  {{ t().shared.actions.change }}
                </button>
              </div>
            } @else {
              <label class="search">
                <svg class="i" viewBox="0 0 24 24" aria-hidden="true">
                  <circle cx="11" cy="11" r="7" />
                  <path d="m20 20-3.5-3.5" />
                </svg>
                <input
                  #ownField
                  type="search"
                  data-first
                  aria-labelledby="place-dialog-in"
                  role="combobox"
                  aria-autocomplete="list"
                  aria-controls="place-dialog-list"
                  [attr.aria-expanded]="true"
                  [attr.aria-activedescendant]="activeOption()"
                  [value]="form.text"
                  (input)="ownSearch(ownField.value)"
                  (keydown)="key($event)"
                />
              </label>
              <ng-container [ngTemplateOutlet]="listbox" />
            }
          </div>
          <p class="dhint" aria-live="polite">{{ say() }}</p>
          <div class="bar">
            <button
              type="button"
              class="btn small primary"
              [appWrite]="busy()"
              [disabled]="!form.name.trim() || !form.at"
              (click)="createOwn(form)"
            >
              {{ t().shared.actions.create }}
            </button>
            <button type="button" class="btn small" [appWrite]="busy()" (click)="back()">
              {{ t().shared.actions.back }}
            </button>
          </div>
        </div>
      } @else {
        <label class="search">
          <svg class="i" viewBox="0 0 24 24" aria-hidden="true">
            <circle cx="11" cy="11" r="7" />
            <path d="m20 20-3.5-3.5" />
          </svg>
          <input
            #searchField
            type="search"
            data-first
            [placeholder]="t().shared.placeDialog.find"
            [attr.aria-label]="t().shared.placeDialog.find"
            role="combobox"
            aria-autocomplete="list"
            aria-controls="place-dialog-list"
            [attr.aria-expanded]="true"
            [attr.aria-activedescendant]="activeOption()"
            [value]="text()"
            (input)="search(searchField.value)"
            (keydown)="key($event)"
          />
        </label>
        <ng-container [ngTemplateOutlet]="listbox" />
        <p class="dhint" aria-live="polite">{{ say() }}</p>
      }
      <ng-template #listbox>
        <div
          id="place-dialog-list"
          class="dlist"
          role="listbox"
          [attr.aria-label]="t().shared.placeDialog.places"
          [attr.aria-multiselectable]="multi() && !own()"
        >
          @for (line of lines(); track line.id) {
            @if (line.cap) {
              <p class="cap">{{ line.cap }}</p>
            }
            @if (line.kind === 'note') {
              <p class="none-hit">{{ line.name }}</p>
            } @else {
              <button
                type="button"
                role="option"
                tabindex="-1"
                [id]="'place-option-' + $index"
                [class.is-active]="line.id === active()"
                [class.mk]="line.kind === 'create'"
                [attr.aria-selected]="line.ticked ?? false"
                (click)="take(line)"
                (mouseenter)="activeId.set(line.id)"
              >
                <span class="name">
                  @if (ticks() && line.kind !== 'create') {
                    <span class="tickbox" aria-hidden="true">
                      @if (line.ticked) {
                        <svg class="i" viewBox="0 0 24 24"><path d="M20 6 9 17l-5-5" /></svg>
                      }
                    </span>
                  }
                  <span
                    >{{ line.name }}
                    @if (line.aka) {
                      <span class="aka">({{ line.aka }})</span>
                    }
                    @if (line.hint) {
                      <span class="hint">{{ line.hint }}</span>
                    }
                  </span>
                </span>
              </button>
            }
          }
        </div>
      </ng-template>
      @if (error(); as message) {
        <p class="notice-error" role="alert">{{ message }}</p>
      }
      <div class="dfoot">
        <button type="button" class="btn" (click)="closed.emit()">
          {{ t().shared.actions.cancel }}
        </button>
        @if (multi() && !own()) {
          <button
            type="button"
            class="btn primary"
            [appWrite]="busy()"
            [disabled]="nothingChosen()"
            (click)="saved.emit(chosen())"
          >
            {{ t().shared.actions.save }}
          </button>
        }
      </div>
    </dialog>
  `,
  imports: [NgTemplateOutlet, WriteControl],
  styleUrl: './place-dialog.css',
})
export class PlaceDialog {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  readonly title = input.required<string>();
  /** The known places to choose from, by name. */
  readonly options = input<readonly PlaceOption[]>([]);
  /** Several places are ticked and Save takes them; otherwise a click picks one. */
  readonly multi = input(false);
  /** What is marked is a spelling: Remote and No place are offered first; only with `multi`. */
  readonly spelling = input(false);
  /** All places: nothing is ticked, a place there is is picked and a new one stored. */
  readonly add = input(false);
  /** Whether typing finds the places the server knows and offers a place of one's own. */
  readonly beyond = input(true);
  /** What the server found for `query`; `null` while nothing is asked or the answer is on its way. */
  readonly found = input<PlaceSearch | null>(null);
  /** The search for `query` failed: no answer is awaited, so a place of one's own can be offered. */
  readonly searchFailed = input(false);
  /** A request of the page is on its way: Save and Create wait. */
  readonly busy = input(false);
  /** Why the last Save or store failed; `null` for none. */
  readonly error = input<string | null>(null);
  /** What is ticked; the page adds a place it stored. */
  readonly chosen = model<PlaceChoice>(NOTHING_CHOSEN);
  /** What the page asks the server: the text typed and, in the form, the kinds a new place stands in. */
  readonly query = model<PlaceQuery>({ text: '', kinds: ALL });

  /** A place there is, clicked without `multi`. */
  readonly picked = output<string>();
  /** With `multi`: Save, with what is ticked. */
  readonly saved = output<PlaceChoice>();
  /** A place to store with what stands above it. */
  readonly create = output<PlaceToStore>();
  /** Cancel or `Esc`. */
  readonly closed = output<void>();

  protected readonly text = signal('');
  protected readonly own = signal<OwnPlace | null>(null);
  /** The line the user moved to; the first line takes over when it is gone. */
  protected readonly activeId = signal<string | null>(null);

  /** The list, the form, or the form with its place chosen: the focus goes to the search of each. */
  private readonly stage = computed(() => {
    const own = this.own();
    if (!own) return 'list';
    return own.at ? 'chosen' : 'form';
  });
  protected readonly ticks = computed(() => this.multi() && !this.add() && !this.own());
  protected readonly nothingChosen = computed(() => {
    const { placeIds, remote, noPlace } = this.chosen();
    return !remote && !noPlace && placeIds.length === 0;
  });
  /** The answer of the server, when it is for what is typed now. */
  private readonly answer = computed(() => {
    const found = this.found();
    const typed = this.own()?.text ?? this.text();
    if (!found || fold(this.query().text) !== fold(typed) || !typed.trim()) return null;
    return searchInCountryNames(found, this.i18n.formats());
  });

  protected readonly lines = computed<Line[]>(() => {
    const own = this.own();
    return own ? this.ownLines(own) : this.mainLines();
  });
  protected readonly active = computed(() => {
    const takeable = this.lines().filter((line) => line.kind !== 'note');
    const chosen = this.activeId();
    if (chosen && takeable.some((line) => line.id === chosen)) return chosen;
    const typed = this.own()?.text ?? this.text();
    if (!typed.trim()) return null;
    const leads = this.add() || this.own() !== null;
    const first = leads
      ? undefined
      : (takeable.find((line) => line.kind === 'found') ??
        takeable.find((line) => line.kind !== 'no-place' && line.kind !== 'create'));
    return (first ?? takeable[0])?.id ?? null;
  });
  protected readonly activeOption = computed(() => {
    const index = this.lines().findIndex((line) => line.id === this.active());
    return index < 0 ? null : `place-option-${index}`;
  });
  protected readonly say = computed(() => {
    const own = this.own();
    const words = this.t().shared.placeDialog;
    if (own?.at) return ownText(this.placeWords(), own.name, own.at);
    const line = this.lines().find((it) => it.id === this.active());
    if (line?.say) return line.say;
    if (own) {
      return own.kind === 'district' ? words.districtStands : words.cityStands;
    }
    if (this.text().trim() || !this.beyond()) return '';
    return this.add() ? words.addIdle : words.moreIdle;
  });

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  constructor() {
    const before = inject(DOCUMENT).activeElement;
    afterNextRender(() => {
      const dialog = this.dialog().nativeElement;
      // jsdom has no modal dialogs; the attribute shows it there all the same.
      if (typeof dialog.showModal === 'function') dialog.showModal();
      else dialog.setAttribute('open', '');
    });
    afterRenderEffect(() => {
      this.stage();
      this.dialog().nativeElement.querySelector<HTMLElement>('[data-first]')?.focus();
    });
    inject(DestroyRef).onDestroy(() => {
      if (before instanceof HTMLElement && before.isConnected) before.focus();
    });
  }

  private mainLines(): Line[] {
    const place = this.placeWords();
    const words = place.words;
    const raw = this.text().trim();
    const answer = this.answer();
    const known = this.knownLines(fold(raw), answer);
    const ticked = new Set(this.chosen().placeIds);
    const hit = known.some((line) => line.option && !ticked.has(line.option.id));
    const lines = [
      ...this.remoteLine(fold(raw)),
      ...this.noPlaceLine(fold(raw)),
      ...(!this.add() || raw ? known : []),
    ];
    if (!this.beyond() || !raw) {
      return raw && !hit ? [...lines, note(words.noKnown(raw))] : lines;
    }
    const end = this.add() ? words.endAdd : this.multi() ? words.endTick : words.endChoose;
    (answer?.found ?? []).forEach((found, index) =>
      lines.push(
        this.foundLine(found, index, `${addsText(place, found)}${end}${townsText(place, found, this.options())}`),
      ),
    );
    lines.push(...moreLines(words, answer));
    if (!answer && !this.searchFailed()) {
      lines.push(note(words.searching));
      return lines;
    }
    if (answer && answer.found.length === 0 && !hit) {
      lines.push(note(words.notFound(raw)));
    }
    lines.push({
      id: 'create',
      kind: 'create',
      name: words.createLine(raw),
      say: words.createSay,
    });
    return lines;
  }

  /** Whether the text is the start of a word for Remote: in English or in the language of the interface. */
  private namesRemote(typed: string): boolean {
    return ['remote', ...this.t().shared.place.remoteWords].some((word) =>
      fold(word).includes(typed),
    );
  }

  /** Remote, first, while the text could be it or it is ticked. */
  private remoteLine(typed: string): Line[] {
    const chosen = this.chosen().remote;
    if (!this.multi() || !this.spelling() || (typed && !this.namesRemote(typed) && !chosen)) {
      return [];
    }
    return [
      {
        id: 'remote',
        kind: 'remote',
        name: this.t().shared.place.remote,
        ticked: chosen,
        say: '',
      },
    ];
  }

  /** No place, after Remote, while the text is the start of it or it is ticked. */
  private noPlaceLine(typed: string): Line[] {
    const { noPlace: name, noPlaceHint: hint } = this.t().shared.place;
    const chosen = this.chosen().noPlace;
    const named = ['No place', name].some((word) => fold(word).startsWith(typed));
    if (!this.multi() || !this.spelling() || (!named && !chosen)) return [];
    return [{ id: 'no-place', kind: 'no-place', name, hint, ticked: chosen, say: '' }];
  }

  /** The places there are that the text names, by their name or another the server knows; ticked ones first. */
  private knownLines(typed: string, answer: PlaceSearch | null): Line[] {
    const ticked = new Set(this.chosen().placeIds);
    const aka = new Map((answer?.known ?? []).map((known) => [known.id, known.matched]));
    const akaOf = (option: PlaceOption) =>
      aka.get(option.id) ?? (option.regionId ? aka.get(option.regionId) : null) ?? null;
    return [...this.options()]
      .sort((a, b) => Number(ticked.has(b.id)) - Number(ticked.has(a.id)))
      .filter(
        (option) =>
          ticked.has(option.id) || !typed || fold(option.name).includes(typed) || akaOf(option),
      )
      .map((option) => ({
        id: `k:${option.id}`,
        kind: 'known' as const,
        option,
        name: option.name,
        aka: fold(option.name).includes(typed) ? null : akaOf(option),
        hint: option.hint,
        ticked: this.ticks() && ticked.has(option.id),
        say: this.add() ? this.t().shared.placeDialog.known(option.name) : '',
      }));
  }

  private ownLines(own: OwnPlace): Line[] {
    const place = this.placeWords();
    const words = place.words;
    const raw = own.text.trim();
    const typed = fold(raw);
    const district = own.kind === 'district';
    const lines: Line[] = this.options()
      .filter(
        (option) => standsIn(option, district) && (!typed || fold(option.name).includes(typed)),
      )
      .map((option) => ({
        id: `k:${option.id}`,
        kind: 'known' as const,
        option,
        name: option.name,
        hint: [
          district
            ? words.kinds.city
            : option.kind === 'country'
              ? words.kinds.country
              : words.kinds.region,
          option.where,
        ]
          .filter(Boolean)
          .join(' · '),
        say: ownText(place, own.name, { id: option.id, name: option.name }),
      }));
    const answer = this.answer();
    (answer?.found ?? []).forEach((found, index) =>
      lines.push(this.foundLine(found, index, ownText(place, own.name, { found }))),
    );
    lines.push(...moreLines(words, answer));
    if (lines.length > 0) return lines;
    return [
      note(
        raw
          ? (district ? words.noCity : words.noRegion)(raw)
          : district
            ? words.typeCity
            : words.typeRegion,
      ),
    ];
  }

  private foundLine(found: FoundPlace, index: number, say: string): Line {
    return {
      id: `d:${index}:${found.kind}:${found.name}`,
      kind: 'found',
      found,
      name: found.name,
      aka: found.matched,
      hint: foundHint(this.placeWords(), found),
      cap: index === 0 ? this.t().shared.placeDialog.notYet : undefined,
      say,
    };
  }

  protected search(text: string): void {
    this.text.set(text);
    this.activeId.set(null);
    this.query.set({ text, kinds: ALL });
  }

  protected ownSearch(text: string): void {
    this.changeOwn({ text });
  }

  protected ownKind(kind: 'city' | 'district'): void {
    this.changeOwn({ kind, at: null });
  }

  protected changeOwn(change: Partial<OwnPlace>): void {
    const own = this.own();
    if (!own) return;
    const next = { ...own, ...change };
    this.own.set(next);
    this.activeId.set(null);
    this.query.set({ text: next.text, kinds: next.kind === 'city' ? IN_CITY : IN_DISTRICT });
  }

  protected key(event: KeyboardEvent): void {
    const takeable = this.lines().filter((line) => line.kind !== 'note');
    const at = takeable.findIndex((line) => line.id === this.active());
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      const step = event.key === 'ArrowDown' ? 1 : -1;
      const next = takeable[Math.min(takeable.length - 1, Math.max(0, at + step))];
      if (next) this.activeId.set(next.id);
      return;
    }
    if (event.key === 'Enter' && at >= 0) {
      event.preventDefault();
      this.take(takeable[at]);
    }
  }

  protected take(line: Line): void {
    switch (line.kind) {
      case 'remote':
        this.chosen.update(({ remote }) => ({ ...NOTHING_CHOSEN, remote: !remote }));
        return;
      case 'no-place':
        this.chosen.update(({ noPlace }) => ({ ...NOTHING_CHOSEN, noPlace: !noPlace }));
        return;
      case 'known':
        this.takeKnown(line);
        return;
      case 'found':
        this.takeFound(line);
        return;
      case 'create':
        this.own.set({ name: this.text().trim(), kind: 'city', text: '', at: null });
        this.activeId.set(null);
        this.query.set({ text: '', kinds: IN_CITY });
        return;
      case 'note':
        return;
    }
  }

  private takeKnown(line: Line): void {
    const option = line.option;
    if (!option) return;
    const own = this.own();
    if (own) {
      const id = own.kind === 'city' && option.regionId ? option.regionId : option.id;
      this.changeOwn({ at: { id, name: option.name }, text: '' });
      return;
    }
    if (!this.ticks()) {
      this.picked.emit(option.id);
      return;
    }
    this.chosen.update(({ placeIds }) => ({
      ...NOTHING_CHOSEN,
      placeIds: placeIds.includes(option.id)
        ? placeIds.filter((it) => it !== option.id)
        : [...placeIds, option.id],
    }));
  }

  private takeFound(line: Line): void {
    const found = line.found;
    if (!found) return;
    if (this.own()) {
      this.changeOwn({ at: { found }, text: '' });
      return;
    }
    const place = this.placeWords();
    this.create.emit({ path: found.path, added: `${addsText(place, found, place.words.added)}.` });
    this.search('');
  }

  protected createOwn(own: OwnPlace): void {
    const at = own.at;
    if (!at) return;
    const name = own.name.trim();
    const last: PlaceStep = { kind: own.kind, name };
    const path: PathStep[] = 'id' in at ? [{ id: at.id }, last] : [...at.found.path, last];
    const place = this.placeWords();
    this.create.emit({ path, added: ownText(place, name, at, place.words.added) });
    this.back();
  }

  protected back(): void {
    this.own.set(null);
    this.search('');
  }

  protected atName(at: StandsIn): string {
    return 'id' in at ? at.name : at.found.name;
  }

  protected atHint(at: StandsIn): string {
    if (!('id' in at)) return foundHint(this.placeWords(), at.found);
    return (
      this.options().find((option) => option.id === at.id || option.regionId === at.id)?.where ?? ''
    );
  }

  private placeWords(): PlaceWords {
    const formats = this.i18n.formats();
    return { words: this.t().shared.placeDialog, list: (names) => formats.list(names) };
  }

  protected cancel(event: Event): void {
    event.preventDefault();
    this.closed.emit();
  }
}

function moreLines(words: PlaceWords['words'], answer: PlaceSearch | null): Line[] {
  return answer && answer.more > 0 ? [note(words.more(answer.more))] : [];
}

/** Whether a new district (or city) can stand in the place: a district in a city, a city in a region or country. */
function standsIn(option: PlaceOption, district: boolean): boolean {
  if (district) return option.kind === 'city' || option.kind === 'city_and_region';
  return option.kind === 'country' || option.kind === 'region' || option.kind === 'city_and_region';
}

function note(name: string): Line {
  return { id: `note:${name}`, kind: 'note', name, say: '' };
}
