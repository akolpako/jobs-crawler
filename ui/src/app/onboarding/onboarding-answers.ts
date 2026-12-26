import { computed, effect, inject, Injectable, signal, untracked } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { SourceConfig } from '../api/source';
import { I18n } from '../i18n/i18n';
import {
  byCode,
  countryName,
  covers,
  initialCountry,
  MergedPreset,
  mergePresets,
  workLanguage,
} from './country-presets';
import {
  asProposed as rulesAsProposed,
  defaultRules,
  ENGLISH,
  firstGap,
  HardRule,
  ruleName,
  RuleScope,
} from './hard-rules';
import {
  asProposed as pointsAsProposed,
  defaultPoints,
  liveScore,
  pointText,
  Points,
  sumBad,
} from './points';
import { FIRST_FAIL, FIRST_KEYWORDS, holds, norm, TECH_WORDS } from './words';

/** Who evaluates, as page 8 chose it; the data knows no mode, only whether a key is there. */
export type EvaluationMode = 'agent' | 'builtin';
/** The choice of page 9. */
export type CvChoice = 'file' | 'none';
export type Tier = 'economy' | 'balanced' | 'quality';

/** The answers of pages 3 to 9 as the draft keeps them; the key and the CV file are never in it. */
export interface AnswersSnapshot {
  readonly keywords: readonly string[];
  readonly ownKeywords: readonly string[];
  readonly passOff: readonly string[];
  readonly passPicked: readonly string[];
  readonly ownPass: readonly string[];
  readonly fail: readonly string[];
  readonly ownFail: readonly string[];
  readonly rules: readonly HardRule[] | null;
  readonly points: Points | null;
  readonly notes: string | null;
  /** The sources switched on by page 7, by id. */
  readonly sites: readonly string[];
  readonly schedule: boolean;
  /** `null` while page 8 was not touched: who does the stages stays as stored. */
  readonly chosenMode: EvaluationMode | null;
  /** `null` while the tier of the server stays. */
  readonly tier: Tier | null;
  readonly cv: CvChoice;
  /** `null` while the switch of the server stays. */
  readonly cvAdvice: boolean | null;
}

const FIRST: AnswersSnapshot = {
  keywords: FIRST_KEYWORDS,
  ownKeywords: [],
  passOff: [],
  passPicked: [],
  ownPass: [],
  fail: FIRST_FAIL,
  ownFail: [],
  rules: null,
  points: null,
  notes: null,
  sites: [],
  schedule: false,
  chosenMode: null,
  tier: null,
  cv: 'file',
  cvAdvice: null,
};

/** The pages whose answers live here. */
export type AnswerPage = 3 | 4 | 5 | 6 | 7 | 8 | 9;

/**
 * The answers of pages 3 to 9 while Onboarding runs: one instance per Onboarding, provided by its page. Rules and
 * points stay `null` until the user changes one, so they follow the search words and the language as proposed.
 */
@Injectable()
export class OnboardingAnswers {
  private readonly i18n = inject(I18n);
  private readonly t = this.i18n.t;

  /** The countries Onboarding offers. */
  readonly presets = inject(JobsApi).onboardingCountries();
  /** The countries of page 2, by code. */
  readonly countries = signal<readonly string[]>([]);
  /** The countries were restored and are not yet checked against the presets. */
  private readonly unchecked = signal(true);
  /** The restored draft had no answers: its countries are applied as if just chosen. */
  private unanswered = false;
  /** The countries of the sources page 7 has shown, by id: a site of the whole world has none. */
  private readonly siteCountries = signal<Readonly<Record<string, readonly string[]>>>({});
  /** The presets of the chosen countries as one. */
  readonly merged = computed(() => mergePresets(this.loaded(), this.countries()));
  /** The languages of work and the chosen countries as page 5 writes them. */
  readonly ruleScope = computed<RuleScope>(() => {
    const merged = this.merged();
    const language = this.i18n.language();
    return {
      languages: [ENGLISH, ...merged.languages.map(workLanguage)],
      firstLanguages: [ENGLISH, ...merged.firstLanguages.map(workLanguage)],
      countries: this.countries().map((code) => countryName(code, language)),
    };
  });

  readonly keywords = signal<readonly string[]>(FIRST.keywords);
  readonly ownKeywords = signal<readonly string[]>([]);
  /** The search words taken out of the required words of page 4, in lower case. */
  readonly passOff = signal<readonly string[]>([]);
  /** The required words chosen besides the search words: suggestions and own words, in lower case. */
  readonly passPicked = signal<readonly string[]>([]);
  readonly ownPass = signal<readonly string[]>([]);
  readonly fail = signal<readonly string[]>(FIRST.fail);
  readonly ownFail = signal<readonly string[]>([]);
  private readonly storedRules = signal<readonly HardRule[] | null>(null);
  private readonly storedPoints = signal<Points | null>(null);
  private readonly storedNotes = signal<string | null>(null);
  readonly sites = signal<readonly string[]>([]);
  readonly schedule = signal(false);
  readonly chosenMode = signal<EvaluationMode | null>(null);
  readonly tier = signal<Tier | null>(null);
  readonly cv = signal<CvChoice>('file');
  readonly cvAdvice = signal<boolean | null>(null);
  /** The CV chosen on page 9; the browser does not keep it in the draft. */
  readonly cvFile = signal<File | null>(null);
  /** What the add fields of the open page refuse, by field. */
  readonly typed = signal<Readonly<Record<string, string>>>({});
  /** Grows with every change the user makes, so the draft is written. */
  readonly changes = signal(0);

  /** The search words in lower case, each once: the first group of the required words. */
  readonly fromSearch = computed(() => [...new Set(this.keywords().map(norm))]);
  readonly pass = computed(() => {
    const kept = this.fromSearch().filter((w) => !this.passOff().includes(w));
    return [...kept, ...this.passPicked().filter((w) => !kept.includes(w))];
  });
  /** Words in both lists of page 4: the stop word wins. */
  readonly both = computed(() => this.pass().filter((w) => holds(this.fail(), w)));
  readonly tech = computed(() => this.keywords().filter((w) => holds(TECH_WORDS, w)));
  readonly rules = computed(() => this.storedRules() ?? defaultRules(this.ruleScope()));
  readonly points = computed(() => this.storedPoints() ?? defaultPoints(this.tech().length > 0));
  readonly notes = computed(() => this.storedNotes() ?? this.t().onboarding.points.notesText);

  constructor() {
    effect(() => {
      if (!this.unchecked() || this.presets.status() !== 'resolved') return;
      untracked(() => this.check());
    });
  }

  /** Keeps the restored countries that have a preset; without any, chooses as page 2 starts. */
  private check(): void {
    this.unchecked.set(false);
    const codes = this.loaded().map((p) => p.code);
    const known = this.countries().filter((code) => codes.includes(code));
    if (known.length && this.unanswered) {
      this.countries.set([]);
      this.applyCountries(known);
      return;
    }
    if (known.length) {
      this.countries.set(byCode(known));
      return;
    }
    this.countries.set([]);
    const first = initialCountry(this.loaded(), globalThis.navigator?.languages ?? []);
    if (first) this.applyCountries([first]);
  }

  /** The user chose the countries of page 2. */
  setCountries(codes: readonly string[]): void {
    this.applyCountries(codes);
    this.changes.update((n) => n + 1);
  }

  /**
   * A country added brings its suggestions unchosen, except its first stop words and its first language; a country
   * taken away takes out of the choice what no other chosen country suggests and the user did not type.
   */
  private applyCountries(codes: readonly string[]): void {
    const before = this.merged();
    this.countries.set(byCode(codes));
    const after = this.merged();
    const gone = (key: keyof MergedPreset) => before[key].filter((w) => !holds(after[key], w));
    const keep = (list: readonly string[], drop: readonly string[], own: readonly string[]) =>
      list.filter((w) => holds(own, w) || !holds(drop, w));
    this.keywords.set(keep(this.keywords(), gone('searchWords'), this.ownKeywords()));
    this.passPicked.set(keep(this.passPicked(), gone('passWords'), this.ownPass()));
    const fail = keep(this.fail(), gone('levelFailWords'), this.ownFail());
    const newFail = after.firstFail.filter((w) => !holds(before.firstFail, w) && !holds(fail, w));
    this.fail.set([...fail, ...newFail]);
    this.sites.set(this.sites().filter((id) => this.shown(id, codes)));
    const rules = this.storedRules();
    if (!rules) return;
    const dropped = gone('languages').map(workLanguage);
    const added = after.firstLanguages.filter((l) => !holds(before.languages, l)).map(workLanguage);
    this.storedRules.set(
      rules.map((rule) =>
        rule.key === 'language'
          ? { ...rule, picks: [...rule.picks.filter((p) => !dropped.includes(p)), ...added] }
          : rule,
      ),
    );
  }

  /** Remembers the countries of the sources page 7 shows, so a change of countries drops a site it hides. */
  knowSites(sources: readonly Pick<SourceConfig, 'id' | 'countries'>[]): void {
    this.siteCountries.update((known) => ({
      ...known,
      ...Object.fromEntries(sources.map((s) => [s.id, s.countries])),
    }));
  }

  /** A site page 7 has not shown yet stays: its countries are not known. */
  private shown(id: string, codes: readonly string[]): boolean {
    const countries = untracked(this.siteCountries)[id];
    return !countries || covers({ countries: [...countries] }, codes);
  }

  private loaded() {
    return this.presets.status() === 'resolved' ? this.presets.value() : [];
  }

  snapshot(): AnswersSnapshot {
    return {
      keywords: this.keywords(),
      ownKeywords: this.ownKeywords(),
      passOff: this.passOff(),
      passPicked: this.passPicked(),
      ownPass: this.ownPass(),
      fail: this.fail(),
      ownFail: this.ownFail(),
      rules: this.storedRules(),
      points: this.storedPoints(),
      notes: this.storedNotes(),
      sites: this.sites(),
      schedule: this.schedule(),
      chosenMode: this.chosenMode(),
      tier: this.tier(),
      cv: this.cv(),
      cvAdvice: this.cvAdvice(),
    };
  }

  /**
   * Takes the answers and countries of a draft; without one Onboarding starts as proposed. The countries are checked
   * against the presets once they are read.
   */
  restore(snapshot: AnswersSnapshot | null, countries: readonly string[] = []): void {
    const s = snapshot ?? FIRST;
    this.unanswered = snapshot === null;
    this.countries.set(countries);
    this.unchecked.set(true);
    this.keywords.set(s.keywords);
    this.ownKeywords.set(s.ownKeywords);
    this.passOff.set(s.passOff);
    this.passPicked.set(s.passPicked);
    this.ownPass.set(s.ownPass);
    this.fail.set(s.fail);
    this.ownFail.set(s.ownFail);
    this.storedRules.set(s.rules);
    this.storedPoints.set(s.points);
    this.storedNotes.set(s.notes);
    this.sites.set(s.sites);
    this.schedule.set(s.schedule);
    this.chosenMode.set(s.chosenMode);
    this.tier.set(s.tier);
    this.cv.set(s.cv);
    this.cvAdvice.set(s.cvAdvice);
    this.cvFile.set(null);
    this.typed.set({});
  }

  /** Records a change of the user; every setter of a step goes through it. */
  change<T>(target: { set(value: T): void }, value: T): void {
    target.set(value);
    this.changes.update((n) => n + 1);
  }

  setRules(rules: readonly HardRule[]): void {
    this.change(this.storedRules, rules);
  }

  setPoints(points: Points): void {
    this.change(this.storedPoints, points);
  }

  setNotes(notes: string): void {
    this.change(this.storedNotes, notes);
  }

  /** What the add field `field` refuses; empty clears it. */
  refuse(field: string, why: string): void {
    this.typed.update((typed) => ({ ...typed, [field]: why }));
  }

  /** Why "Дальше" is inactive on `page`; empty when it passes. */
  blocker(page: number): string {
    const w = this.t().onboarding;
    const typed = Object.values(this.typed()).find((why) => !!why);
    switch (page) {
      case 2:
        return this.countries().length ? '' : w.country.needOne;
      case 3:
        if (!this.keywords().length) return w.search.needOne;
        return typed ? w.search.badWord : '';
      case 4:
        if (!this.pass().length) return w.titleFilter.noNeed;
        return typed ? w.titleFilter.starWhy : '';
      case 5:
        return this.rulesBlocker();
      case 6:
        return this.pointsBlocker();
      case 9:
        return typed ?? '';
      default:
        return '';
    }
  }

  /** Page `page` is as Onboarding proposed it, so "Пропустить" may leave it so. */
  asProposed(page: number): boolean {
    if (page === 5) return rulesAsProposed(this.rules(), this.ruleScope());
    if (page === 6) {
      return pointsAsProposed(this.points(), this.tech().length > 0) && this.storedNotes() === null;
    }
    if (page === 7) return !this.schedule() && this.sites().length === 0;
    if (page === 9) return this.cv() === 'file' && !this.cvFile();
    return false;
  }

  private rulesBlocker(): string {
    const w = this.t().onboarding.rules;
    const found = firstGap(this.rules(), w);
    if (!found) return '';
    if (found.rule.key !== null) return w.blocked.builtIn(ruleName(found.rule, w));
    return w.blocked[found.gap === 'twice' ? 'twice' : found.gap === 'name' ? 'name' : 'fail'];
  }

  private pointsBlocker(): string {
    const w = this.t().onboarding.points;
    const points = this.points();
    const all = [...points.plus, ...points.minus];
    if (!liveScore(points, w)) return w.noPoint;
    if (all.some((p) => sumBad(p, this.merged().currencies))) return w.sumOrOff;
    return all.some((p) => p.on && !pointText(p, w, this.tech()).trim()) ? w.emptyText : '';
  }
}

function strings(value: unknown): value is string[] {
  return Array.isArray(value) && value.every((v) => typeof v === 'string');
}

/** The answers of a stored draft, `null` when they are missing or not of this format. */
export function parseAnswers(value: unknown): AnswersSnapshot | null {
  if (typeof value !== 'object' || value === null) return null;
  const s = value as Record<string, unknown>;
  const lists = ['keywords', 'ownKeywords', 'passOff', 'passPicked', 'ownPass', 'fail', 'ownFail'];
  if (!lists.every((key) => strings(s[key]))) return null;
  const rules = Array.isArray(s['rules']) || s['rules'] === null;
  const points = (typeof s['points'] === 'object' && s['points'] !== null) || s['points'] === null;
  const notes = typeof s['notes'] === 'string' || s['notes'] === null;
  if (!(rules && points && notes)) return null;
  return { ...FIRST, ...(value as AnswersSnapshot), ...later(s) };
}

const TIERS: readonly unknown[] = ['economy', 'balanced', 'quality'];

/**
 * A draft of an earlier version has `mode`, written also when page 8 was never touched. Its `agent` was the default, so
 * only its `builtin` is surely a choice.
 */
function chosenMode(s: Record<string, unknown>): EvaluationMode | null {
  const chosen = s['chosenMode'];
  if (chosen === 'agent' || chosen === 'builtin') return chosen;
  return s['mode'] === 'builtin' ? 'builtin' : null;
}

/** The answers of pages 7 to 9, which a draft of pages 3 to 6 does not have yet: the first ones in their place. */
function later(s: Record<string, unknown>): Partial<AnswersSnapshot> {
  return {
    sites: strings(s['sites']) ? s['sites'] : FIRST.sites,
    schedule: s['schedule'] === true,
    chosenMode: chosenMode(s),
    tier: TIERS.includes(s['tier']) ? (s['tier'] as Tier) : null,
    cv: s['cv'] === 'none' ? 'none' : 'file',
    cvAdvice: typeof s['cvAdvice'] === 'boolean' ? s['cvAdvice'] : null,
  };
}
