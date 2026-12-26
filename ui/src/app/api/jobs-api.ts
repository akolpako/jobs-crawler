import { HttpClient, httpResource } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  Application,
  ApplicationChange,
  ApplicationPage,
  ApplicationQuery,
  ApplicationRegistration,
  Registered,
} from './application';
import { ImportPreview, ImportResult } from './archive';
import { Company, CompanyEdit } from './company';
import { CvFit, CvResponse, CvText } from './cv';
import { CriteriaSave, CriteriaSaved, CriteriaVersion } from './criteria';
import { Comparison, DuplicateDecision, DuplicatePage, JournalVerdict, Related } from './duplicate';
import {
  ModelChoices,
  ModelKey,
  ModelOptions,
  ModelPlan,
  ModelSettings,
  ModelUsage,
  ProviderKind,
  ProviderOption,
} from './model';
import { ModelAnswer, ModelCalls } from './model-calls';
import {
  OnboardedResponse,
  OnboardingCountry,
  OnboardingRequest,
  OnboardingStatus,
} from './onboarding';
import { Pipeline } from './pipeline';
import {
  Place,
  PlaceChange,
  PlaceQuery,
  Places,
  PlaceSearch,
  PathStep,
  Spelling,
  SpellingCount,
  SpellingMark,
} from './place';
import { ProposalAnswer, RuleProposal } from './proposal';
import { RejectReason, Review } from './review';
import {
  CollectRequest,
  CollectResponse,
  Launch,
  LaunchPage,
  Run,
  RunPage,
  RunRequests,
  SkippedVacancy,
} from './run';
import { Settings, TitleAudit, TitleRules, TitleRulesChange } from './settings';
import { SourceConfig, SourceEdit } from './source';
import { Stats } from './stats';
import { StatusDecision, VacancyDetail, VacancyPage } from './vacancy';

/** A zip goes as it is, whatever type the browser gives the file. */
const ZIP_BODY = { 'Content-Type': 'application/zip' };

export interface VacancyQuery {
  /** Empty for every status. */
  readonly status: readonly string[];
  /** A band, without watched companies, or `watch` for the rated vacancies of watched companies; empty for any. */
  readonly group?: string;
  /** A hard filter key, `company_blocked` included: vacancies with it among their rules; empty for any. */
  readonly criterion?: string;
  /** Only those one start of the collector found; empty for any. */
  readonly launchId?: string;
  /** Empty for every source. */
  readonly source: string;
  /** Part of the role or the company; empty for no search. */
  readonly q: string;
  readonly page: number;
}

/**
 * The server's REST API; its shapes live in this folder, one file per resource, and enums travel as lower-case keys.
 * Reads are resources that follow their parameters and must be created in an injection
 * context, for example in a component field; writes are promises.
 */
@Service()
export class JobsApi {
  private readonly http = inject(HttpClient);

  /** A page of vacancies; nothing is read while the query is `undefined`. */
  vacancies(query: () => VacancyQuery | undefined) {
    return httpResource<VacancyPage>(() => {
      const asked = query();
      if (asked === undefined) return undefined;
      const { status, group, criterion, launchId, source, q, page } = asked;
      const params: Record<string, string | number | readonly string[]> = { page };
      if (status.length > 0) params['status'] = status;
      if (group) params['group'] = group;
      if (criterion) params['criterion'] = criterion;
      if (launchId) params['launchId'] = launchId;
      if (source) params['source'] = source;
      if (q.trim()) params['q'] = q.trim();
      return { url: '/api/vacancies', params };
    });
  }

  /** A page of applications, newest sent first; the request follows the query. */
  applications(query: () => ApplicationQuery) {
    return httpResource<ApplicationPage>(() => {
      const asked = query();
      const params: Record<string, string | number> = { segment: asked.segment };
      if (asked.q.trim()) params['q'] = asked.q.trim();
      if ('around' in asked) params['around'] = asked.around;
      else if ('aroundVacancy' in asked) params['aroundVacancy'] = asked.aroundVacancy;
      else params['page'] = asked.page;
      return { url: '/api/applications', params };
    });
  }

  /** Adds an event to an application or changes its day sent, channel or salary. */
  changeApplication(id: string, change: ApplicationChange): Promise<Application> {
    return firstValueFrom(
      this.http.patch<Application>(`/api/applications/${encodeURIComponent(id)}`, change),
    );
  }

  /** Registers an application sent outside the pipeline; one stored already comes back unchanged. */
  async registerApplication(registration: ApplicationRegistration): Promise<Registered> {
    const response = await firstValueFrom(
      this.http.post<Application>('/api/applications', registration, { observe: 'response' }),
    );
    if (response.body === null)
      throw new Error('The server answered a registration without a body.');
    return { application: response.body, created: response.status === 201 };
  }

  /**
   * The vacancies the employer closed in the last 30 days while they were shortlisted, in work or ready, latest closed
   * first.
   */
  closedVacancies(page: () => number) {
    return httpResource<VacancyPage>(() => ({
      url: '/api/vacancies/closed',
      params: { page: page() },
    }));
  }

  /** Starts of the collector with the runs of their sources, latest first. */
  launches(page: () => number) {
    return httpResource<LaunchPage>(() => ({
      url: '/api/runs',
      params: { stage: 'collect', page: page() },
    }));
  }

  /** What a collect run asked its site for, newest first, and what it waits for while it goes. */
  runRequests(query: () => { readonly id: string; readonly page: number }) {
    return httpResource<RunRequests>(() => {
      const { id, page } = query();
      return { url: `/api/runs/${encodeURIComponent(id)}/requests`, params: { page } };
    });
  }

  /**
   * The model calls of a built-in run; read again when `key` changes, such as when the run ends. An old run without
   * a journal answers empty lists.
   */
  modelCalls(query: () => { readonly id: string; readonly key: string } | null) {
    return httpResource<ModelCalls>(() => {
      const read = query();
      if (!read) return undefined;
      return {
        url: `/api/runs/${encodeURIComponent(read.id)}/model-calls`,
        params: { read: read.key },
      };
    });
  }

  /** The answer of one model call; rejects with a 404 once the answer is no longer kept. */
  modelAnswer(runId: string, callId: string): Promise<ModelAnswer> {
    return firstValueFrom(
      this.http.get<ModelAnswer>(
        `/api/runs/${encodeURIComponent(runId)}/model-calls/${encodeURIComponent(callId)}/answer`,
      ),
    );
  }

  pipeline() {
    return httpResource<Pipeline>(() => '/api/pipeline');
  }

  /** The countries Onboarding offers, by code. */
  onboardingCountries() {
    return httpResource<OnboardingCountry[]>(() => '/api/onboarding/countries', {
      defaultValue: [],
    });
  }

  sources() {
    return httpResource<SourceConfig[]>(() => '/api/sources', { defaultValue: [] });
  }

  /** The sources as they are now, such as before a start asks how many requests it may send. */
  readSources(): Promise<SourceConfig[]> {
    return firstValueFrom(this.http.get<SourceConfig[]>('/api/sources'));
  }

  readOnboarding(): Promise<OnboardingStatus> {
    return firstValueFrom(this.http.get<OnboardingStatus>('/api/onboarding'));
  }

  /** Writes the answers of Onboarding; 400 names the part refused, 409 when settings exist already. */
  onboard(request: OnboardingRequest): Promise<OnboardedResponse> {
    return firstValueFrom(this.http.post<OnboardedResponse>('/api/onboarding', request));
  }

  readSettings(): Promise<Settings> {
    return firstValueFrom(this.http.get<Settings>('/api/settings'));
  }

  settings() {
    return httpResource<Settings>(() => '/api/settings');
  }

  /** The CV of the user with its checks and general recommendations; `cv: null` without one. */
  cv() {
    return httpResource<CvResponse>(() => '/api/cv');
  }

  cvText(): Promise<CvText> {
    return firstValueFrom(this.http.get<CvText>('/api/cv/text'));
  }

  /**
   * Uploads the CV: without `version` only the first one, a replacement sends the version it read. 400 for a file the
   * server refuses, 409 when the CV changed meanwhile.
   */
  uploadCv(file: File, version: number | null): Promise<CvResponse> {
    const body = new FormData();
    body.append('file', file, file.name);
    const params: Record<string, number> = version === null ? {} : { version };
    return firstValueFrom(this.http.post<CvResponse>('/api/cv', body, { params }));
  }

  /** 409 when the CV changed since `version` was read, 404 when there is none. */
  deleteCv(version: number): Promise<void> {
    return firstValueFrom(this.http.delete<void>('/api/cv', { params: { version } }));
  }

  /** Starts the general recommendations in the background; 409 while a call for them goes, 400 when none can start. */
  startCvReview(): Promise<{ runId: string }> {
    return firstValueFrom(this.http.post<{ runId: string }>('/api/cv/review', null));
  }

  /** The CV against one vacancy: the checks without a model and the recommendations of a call for it. */
  cvFit(id: () => string | null) {
    return httpResource<CvFit>(() => {
      const value = id();
      return value === null ? undefined : `/api/vacancies/${encodeURIComponent(value)}/cv-fit`;
    });
  }

  /** Starts the recommendations for a vacancy in the background; 409 while a call for it goes, 400 when none can start. */
  startCvFit(id: string): Promise<{ runId: string }> {
    return firstValueFrom(
      this.http.post<{ runId: string }>(`/api/vacancies/${encodeURIComponent(id)}/cv-fit`, null),
    );
  }

  /** The AI settings of this machine; the defaults until they are saved. */
  modelSettings() {
    return httpResource<ModelSettings>(() => '/api/model/settings');
  }

  /**
   * The providers, their models, the tasks and the presets a plan is made of; no call to a provider. With `wanted`,
   * only while it says so.
   */
  modelOptions(wanted: () => boolean = () => true) {
    return httpResource<ModelOptions>(() => (wanted() ? '/api/model/options' : undefined));
  }

  /** The stored choice for each AI task; `version` is null until one is saved. */
  modelPlan(wanted: () => boolean = () => true) {
    return httpResource<ModelPlan>(() => (wanted() ? '/api/model/plan' : undefined));
  }

  /** The options as they are now, after a key was changed. */
  readModelOptions(): Promise<ModelOptions> {
    return firstValueFrom(this.http.get<ModelOptions>('/api/model/options'));
  }

  /** The plan as stored now. */
  readModelPlan(): Promise<ModelPlan> {
    return firstValueFrom(this.http.get<ModelPlan>('/api/model/plan'));
  }

  /** Rejects with a 409 on an old `version` and a 400 that names the refused task in `task`. */
  saveModelPlan(plan: ModelPlan): Promise<ModelPlan> {
    return firstValueFrom(this.http.put<ModelPlan>('/api/model/plan', plan));
  }

  /** Checks a key at its provider and stores it; a 400 when refused, and an unreachable provider stores it unchecked. */
  saveProviderKey(provider: ProviderKind, key: string): Promise<ProviderOption> {
    return firstValueFrom(
      this.http.put<ProviderOption>(`/api/model/providers/${provider}`, { key }),
    );
  }

  /** Asks the provider about the stored key again; a 400 when it refuses the key, a 503 when it does not answer. */
  checkProvider(provider: ProviderKind): Promise<ProviderOption> {
    return firstValueFrom(
      this.http.post<ProviderOption>(`/api/model/providers/${provider}/check`, null),
    );
  }

  /** A 409 names the `tasks` that use the provider, unless `release` leaves them without a model. */
  deleteProvider(provider: ProviderKind, release: boolean): Promise<void> {
    return firstValueFrom(
      this.http.delete<void>(`/api/model/providers/${provider}`, {
        params: release ? { release: true } : {},
      }),
    );
  }

  /** The runs of the built-in evaluation of the last 30 days and what they cost. */
  modelUsage() {
    return httpResource<ModelUsage>(() => '/api/model/usage');
  }

  /** The AI settings as stored now, for the question before a built-in run. */
  readModelSettings(): Promise<ModelSettings> {
    return firstValueFrom(this.http.get<ModelSettings>('/api/model/settings'));
  }

  /**
   * Starts the built-in evaluation. Rejects with a 409 while one runs or nothing waits, a 400 without a key or with a
   * model of unknown price.
   */
  startBuiltIn(): Promise<{ runId: string }> {
    return firstValueFrom(this.http.post<{ runId: string }>('/api/evaluation/runs', null));
  }

  /** The vacancies the built-in evaluation passes over, the latest refusal first. */
  skippedVacancies() {
    return httpResource<SkippedVacancy[]>(() => '/api/evaluation/skipped');
  }

  /** Lets the next built-in run take the skipped vacancies again; rejects with a 409 while a run goes. */
  resetSkipped(): Promise<void> {
    return firstValueFrom(this.http.post<void>('/api/evaluation/skipped/reset', null));
  }

  /** As `resetSkipped` for one vacancy; a 409 also when it is not skipped. */
  resetSkippedOne(vacancyId: string): Promise<void> {
    return firstValueFrom(
      this.http.post<void>(`/api/evaluation/skipped/${encodeURIComponent(vacancyId)}/reset`, null),
    );
  }

  /** Asks a running collection to stop after the requests under way; a 409 once it has ended. */
  stopLaunch(launchId: string): Promise<Launch> {
    return firstValueFrom(
      this.http.post<Launch>(`/api/runs/launches/${encodeURIComponent(launchId)}/stop`, null),
    );
  }

  /** Asks the built-in run to stop after the call under way; rejects with a 409 when it no longer runs. */
  stopBuiltIn(id: string): Promise<Run> {
    return firstValueFrom(
      this.http.post<Run>(`/api/evaluation/runs/${encodeURIComponent(id)}/stop`, null),
    );
  }

  /** Answers 409 when `version` is not the stored one. */
  saveModelSettings(settings: ModelSettings): Promise<ModelSettings> {
    return firstValueFrom(this.http.put<ModelSettings>('/api/model/settings', settings));
  }

  /** The key of the provider, never the key itself. */
  modelKey() {
    return httpResource<ModelKey>(() => '/api/model/key');
  }

  readModelKey(): Promise<ModelKey> {
    return firstValueFrom(this.http.get<ModelKey>('/api/model/key'));
  }

  saveModelKey(key: string): Promise<ModelKey> {
    return firstValueFrom(this.http.put<ModelKey>('/api/model/key', { key }));
  }

  deleteModelKey(): Promise<ModelKey> {
    return firstValueFrom(this.http.delete<ModelKey>('/api/model/key'));
  }

  /**
   * Asks the provider for the models of the stored key; spends no tokens. Answers 400 when the provider refuses the
   * key and 503 when it cannot be reached; the outcome is stored either way.
   */
  checkModelKey(): Promise<ModelKey> {
    return firstValueFrom(this.http.post<ModelKey>('/api/model/key/check', null));
  }

  /**
   * What each tier gives now, counted from the last check of the key without asking the provider. Each new value of
   * `revision` reads them anew and drops a read still under way, which a reload would keep; the server ignores `read`.
   */
  modelChoices(revision: () => number) {
    return httpResource<ModelChoices>(() => {
      const read = revision();
      return {
        url: '/api/model/choices',
        params: read ? { read: String(read) } : ({} as Record<string, string>),
      };
    });
  }

  /** The reasons to reject a vacancy, from the active criteria: the most used first, `other` last. */
  rejectReasons() {
    return httpResource<RejectReason[]>(() => '/api/reject-reasons', { defaultValue: [] });
  }

  /** Records of one evaluation stage, latest first: `filter` and `rating` of the agent, `evaluate` of the built-in run. */
  evaluationRuns(stage: 'filter' | 'rating' | 'evaluate') {
    return httpResource<RunPage>(() => ({ url: '/api/runs', params: { stage, page: 0 } }));
  }

  review() {
    return httpResource<Review>(() => '/api/review');
  }

  /** Nothing is read while the id is `null`. */
  vacancy(id: () => string | null) {
    return httpResource<VacancyDetail>(() => {
      const value = id();
      return value === null ? undefined : `/api/vacancies/${encodeURIComponent(value)}`;
    });
  }

  readVacancy(id: string): Promise<VacancyDetail> {
    return firstValueFrom(this.http.get<VacancyDetail>(`/api/vacancies/${encodeURIComponent(id)}`));
  }

  /** The numbers of the days from `from` to `to`, ISO dates. */
  /** Nothing is read while the period is `undefined`. */
  stats(period: () => { from: string; to: string } | undefined) {
    return httpResource<Stats>(() => {
      const params = period();
      return params === undefined ? undefined : { url: '/api/stats', params };
    });
  }

  /** The ids of the companies with a logo; nothing is asked while `asked` is false. */
  companyLogos(asked: () => boolean) {
    return httpResource<string[]>(() => (asked() ? '/api/companies/logos' : undefined), {
      defaultValue: [],
    });
  }

  readCompanies(): Promise<Company[]> {
    return firstValueFrom(this.http.get<Company[]>('/api/companies'));
  }

  companies() {
    return httpResource<Company[]>(() => '/api/companies', { defaultValue: [] });
  }

  /** The first page of the vacancies of a company in any status, newest posting first; nothing while it is `null`. */
  companyVacancies(companyId: () => string | null) {
    return httpResource<VacancyPage>(() => {
      const value = companyId();
      return value === null
        ? undefined
        : { url: '/api/vacancies', params: { companyId: value, page: 0 } };
    });
  }

  /** Nothing is read while the id is `null`. */
  company(id: () => string | null) {
    return httpResource<Company>(() => {
      const value = id();
      return value === null ? undefined : `/api/companies/${encodeURIComponent(value)}`;
    });
  }

  /** The active version; 404 until criteria are saved. */
  criteria() {
    return httpResource<CriteriaVersion>(() => '/api/criteria');
  }

  /** Newest first. */
  criteriaVersions() {
    return httpResource<CriteriaVersion[]>(() => '/api/criteria/versions', { defaultValue: [] });
  }

  readCriteria(): Promise<CriteriaVersion> {
    return firstValueFrom(this.http.get<CriteriaVersion>('/api/criteria'));
  }

  readCriteriaVersions(): Promise<CriteriaVersion[]> {
    return firstValueFrom(this.http.get<CriteriaVersion[]>('/api/criteria/versions'));
  }

  /** How many vacancies a save would send back to evaluation now. */
  reevaluation(): Promise<{ count: number }> {
    return firstValueFrom(this.http.get<{ count: number }>('/api/criteria/reevaluation'));
  }

  saveCriteria(criteria: CriteriaSave, reevaluate: boolean): Promise<CriteriaSaved> {
    return firstValueFrom(
      this.http.put<CriteriaSaved>('/api/criteria', criteria, { params: { reevaluate } }),
    );
  }

  /** Rejects with a 409 when the status does not allow the change. */
  setStatus(id: string, decision: StatusDecision): Promise<VacancyDetail> {
    return firstValueFrom(
      this.http.patch<VacancyDetail>(`/api/vacancies/${encodeURIComponent(id)}/status`, decision),
    );
  }

  /** Puts a rated new vacancy on the watch list (`true`) or takes it back to its band; a 409 for another status. */
  setWatched(id: string, watched: boolean): Promise<VacancyDetail> {
    const url = `/api/vacancies/${encodeURIComponent(id)}/watch`;
    return firstValueFrom(
      watched ? this.http.put<VacancyDetail>(url, null) : this.http.delete<VacancyDetail>(url),
    );
  }

  addNote(id: string, text: string): Promise<VacancyDetail> {
    return firstValueFrom(
      this.http.post<VacancyDetail>(`/api/vacancies/${encodeURIComponent(id)}/decisions`, { text }),
    );
  }

  /**
   * Merges the vacancy into `into`, or into the one it is linked to: it stays, merged, as a part of that one, and
   * Split takes it out again. Answers the vacancy it is merged into.
   */
  mergeVacancy(id: string, into?: string): Promise<VacancyDetail> {
    return firstValueFrom(
      this.http.post<VacancyDetail>(
        `/api/vacancies/${encodeURIComponent(id)}/merge`,
        into === undefined ? null : { into },
      ),
    );
  }

  /** Takes a merged vacancy out of its group: no link is left and it is evaluated anew. Rejects with a 409 otherwise. */
  splitVacancy(id: string): Promise<VacancyDetail> {
    return firstValueFrom(
      this.http.post<VacancyDetail>(`/api/vacancies/${encodeURIComponent(id)}/split`, null),
    );
  }

  /** The pairs of the journal of duplicates by their latest decision, newest first; empty `verdicts` for all. */
  duplicates(query: () => { readonly verdicts: readonly JournalVerdict[]; readonly page: number }) {
    return httpResource<DuplicatePage>(() => {
      const { verdicts, page } = query();
      const params: Record<string, string | number | readonly string[]> = { page };
      if (verdicts.length > 0) params['verdict'] = verdicts;
      return { url: '/api/duplicates', params };
    });
  }

  /** The entries of the journal with the vacancy, oldest first; of one pair with `otherId`. Nothing while `null`. */
  duplicateDecisions(
    query: () => { readonly vacancyId: string; readonly otherId?: string } | null,
  ) {
    return httpResource<DuplicateDecision[]>(
      () => {
        const value = query();
        if (value === null) return undefined;
        const params: Record<string, string> = { vacancyId: value.vacancyId };
        if (value.otherId) params['otherId'] = value.otherId;
        return { url: '/api/duplicates/decisions', params };
      },
      { defaultValue: [] },
    );
  }

  /** The group of similar vacancies of a vacancy, itself included; nothing is read while the id is `null`. */
  related(id: () => string | null) {
    return httpResource<Related>(() => {
      const value = id();
      return value === null ? undefined : `/api/vacancies/${encodeURIComponent(value)}/related`;
    });
  }

  /** The texts of two vacancies cut into chunks; nothing is read while the pair is `null`. */
  comparison(pair: () => { readonly id: string; readonly otherId: string } | null) {
    return httpResource<Comparison>(() => {
      const value = pair();
      if (value === null) return undefined;
      const id = encodeURIComponent(value.id);
      return `/api/vacancies/${id}/compare/${encodeURIComponent(value.otherId)}`;
    });
  }

  /** The vacancy is not a duplicate of the one it is linked to. */
  notDuplicate(id: string): Promise<VacancyDetail> {
    return firstValueFrom(
      this.http.delete<VacancyDetail>(`/api/vacancies/${encodeURIComponent(id)}/duplicate`),
    );
  }

  /** Rejects with a 409 when a company with the same name is stored. */
  createCompany(edit: CompanyEdit): Promise<Company> {
    return firstValueFrom(this.http.post<Company>('/api/companies', edit));
  }

  /** Rejects with a 409 when the company changed since `edit.version` was read. */
  saveCompany(id: string, edit: CompanyEdit): Promise<Company> {
    return firstValueFrom(this.http.put<Company>(`/api/companies/${encodeURIComponent(id)}`, edit));
  }

  /** Merges `other` into `id` and removes it. */
  mergeCompany(id: string, other: string): Promise<Company> {
    return firstValueFrom(
      this.http.post<Company>(`/api/companies/${encodeURIComponent(id)}/merge`, {
        companyId: other,
      }),
    );
  }

  run(id: string): Promise<Run> {
    return firstValueFrom(this.http.get<Run>(`/api/runs/${encodeURIComponent(id)}`));
  }

  /** Rejects with a 409 while a collection is running. */
  startCollection(request: CollectRequest): Promise<CollectResponse> {
    return firstValueFrom(this.http.post<CollectResponse>('/api/runs', request));
  }

  /** Rejects with a 409 when the source changed since `edit.version` was read. */
  saveSource(id: string, edit: SourceEdit): Promise<SourceConfig> {
    return firstValueFrom(
      this.http.put<SourceConfig>(`/api/sources/${encodeURIComponent(id)}`, edit),
    );
  }

  /** 409 while the server has the source's adapter, a collect run of it goes, or someone saved it in between. */
  removeSource(id: string, version: number): Promise<void> {
    return firstValueFrom(
      this.http.delete<void>(`/api/sources/${encodeURIComponent(id)}`, { params: { version } }),
    );
  }

  resetSourceLimits(id: string): Promise<SourceConfig> {
    return firstValueFrom(
      this.http.post<SourceConfig>(`/api/sources/${encodeURIComponent(id)}/reset-limits`, null),
    );
  }

  saveSettings(settings: Settings): Promise<Settings> {
    return firstValueFrom(this.http.put<Settings>('/api/settings', settings));
  }

  readRuleProposals(): Promise<RuleProposal[]> {
    return firstValueFrom(this.http.get<RuleProposal[]>('/api/rule-proposals'));
  }

  /** All proposals to change the rules, newest first, with the answers. */
  ruleProposals() {
    return httpResource<RuleProposal[]>(() => '/api/rule-proposals', { defaultValue: [] });
  }

  /** Answers a proposal; an accepted one is applied, or comes back `outdated` when its rule changed since. */
  decideProposal(id: string, answer: ProposalAnswer): Promise<RuleProposal> {
    return firstValueFrom(
      this.http.post<RuleProposal>(
        `/api/rule-proposals/${encodeURIComponent(id)}/decision`,
        answer,
      ),
    );
  }

  /** The saved title rules applied to the stored titles, worked out on every read. */
  titleAudit() {
    return httpResource<TitleAudit>(() => '/api/title-rules/audit');
  }

  /** What saving `rules` would do to the stored titles; `undefined` rules ask nothing. */
  titleRulesPreview(rules: () => TitleRules | undefined) {
    return httpResource<TitleRulesChange>(() => {
      const body = rules();
      return body ? { url: '/api/title-rules/preview', method: 'POST', body } : undefined;
    });
  }

  places() {
    return httpResource<Places>(() => '/api/places');
  }

  /**
   * The stored places and the countries, regions and cities the server knows by the beginning of any of their
   * names; nothing is asked while the text is empty.
   */
  searchPlaces(query: () => PlaceQuery) {
    return httpResource<PlaceSearch>(() => {
      const { text, kinds } = query();
      if (!text.trim()) return undefined;
      const params: Record<string, string> = { q: text.trim() };
      if (kinds.length > 0) params['kinds'] = kinds.join(',');
      return { url: '/api/places/search', params };
    });
  }

  /** Rejects with a 409 when something holds the place, saying what, or it changed since `version`. */
  deletePlace(id: string, version: number): Promise<void> {
    return firstValueFrom(
      this.http.delete<void>(`/api/places/${encodeURIComponent(id)}`, {
        params: { version },
      }),
    );
  }

  /** Downloads the file of a country's towns again; rejects with a 409 while it is downloading. */
  downloadTowns(id: string): Promise<void> {
    return firstValueFrom(
      this.http.post<void>(`/api/places/${encodeURIComponent(id)}/towns`, null),
    );
  }

  /**
   * The spellings the agent could not mark and those whose mark the user took off; new ones waiting for the agent are
   * not among them.
   */
  unresolvedSpellings() {
    return httpResource<SpellingCount[]>(() => '/api/places/unresolved', { defaultValue: [] });
  }

  /** The spellings the user decided to give no place. */
  noPlaceSpellings() {
    return httpResource<SpellingCount[]>(() => '/api/places/no-place', { defaultValue: [] });
  }

  /** Marks a spelling: its vacancies get the places, remote work or no place at once. */
  markSpelling(mark: SpellingMark): Promise<Spelling> {
    return firstValueFrom(this.http.post<Spelling>('/api/places/resolve', mark));
  }

  /** Takes the marking off a spelling: its vacancies lose their places and it waits for the agent again. */
  unmarkSpelling(key: string): Promise<Spelling> {
    return firstValueFrom(
      this.http.delete<Spelling>(`/api/place-aliases/${encodeURIComponent(key)}`),
    );
  }

  /** The place the path names: the stored one, or a new one with the missing places above it. */
  createPlace(path: readonly PathStep[]): Promise<Place> {
    return firstValueFrom(this.http.post<Place>('/api/places', { path }));
  }

  /** Rejects with a 409 when the place changed since `change.version`, or another place has the name. */
  changePlace(id: string, change: PlaceChange): Promise<Place> {
    return firstValueFrom(this.http.patch<Place>(`/api/places/${encodeURIComponent(id)}`, change));
  }

  /** Merges `other` into `id` and removes it. */
  mergePlace(id: string, other: string): Promise<Place> {
    return firstValueFrom(
      this.http.post<Place>(`/api/places/${encodeURIComponent(id)}/merge`, { placeId: other }),
    );
  }

  /** Checks an exported zip and counts what its import would replace; writes nothing. 400 for a file it refuses. */
  previewImport(archive: Blob): Promise<ImportPreview> {
    return firstValueFrom(
      this.http.post<ImportPreview>('/api/import/preview', archive, { headers: ZIP_BODY }),
    );
  }

  /** Imports an exported zip, sent again after the preview. 400 for a file it refuses, 409 while a collection runs. */
  importArchive(archive: Blob): Promise<ImportResult> {
    return firstValueFrom(
      this.http.post<ImportResult>('/api/import', archive, { headers: ZIP_BODY }),
    );
  }
}
