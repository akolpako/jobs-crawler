import { Routes } from '@angular/router';
import { pageTitle } from './routing/page-title';
import { discardUnsavedChanges } from './routing/unsaved-changes';
import { evaluateViewAddress } from './evaluate/evaluate-views';
import { appWhenConfigured, onboardingWhenNeeded } from './onboarding/onboarding-gate';

/** The screens of the app inside the shell. */
export const screens: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'digest' },
  {
    path: 'digest',
    title: pageTitle((t) => t.screens.digest),
    loadComponent: () => import('./digest/digest-page').then((m) => m.DigestPage),
  },
  {
    path: 'collect',
    loadComponent: () => import('./collect/collect-page').then((m) => m.CollectPage),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'runs' },
      {
        path: 'runs',
        title: pageTitle(
          (t) => t.titles.runs,
          (t) => t.screens.collect,
        ),
        loadComponent: () => import('./collect/runs-page').then((m) => m.RunsPage),
      },
      {
        path: 'raw',
        title: pageTitle(
          (t) => t.titles.raw,
          (t) => t.screens.collect,
        ),
        loadComponent: () => import('./collect/raw-page').then((m) => m.RawPage),
      },
      {
        path: 'duplicates',
        title: pageTitle(
          (t) => t.titles.duplicates,
          (t) => t.screens.collect,
        ),
        loadComponent: () => import('./collect/duplicates-page').then((m) => m.DuplicatesPage),
      },
    ],
  },
  {
    path: 'evaluate',
    title: pageTitle((t) => t.screens.evaluate),
    loadComponent: () => import('./evaluate/evaluate-page').then((m) => m.EvaluatePage),
  },
  { path: 'evaluate/:view', redirectTo: evaluateViewAddress },
  {
    path: 'review',
    title: pageTitle((t) => t.screens.review),
    loadComponent: () => import('./review/review-page').then((m) => m.ReviewPage),
  },
  {
    path: 'prepare',
    title: pageTitle((t) => t.screens.prepare),
    loadComponent: () => import('./prepare/prepare-page').then((m) => m.PreparePage),
  },
  {
    path: 'applied',
    title: pageTitle((t) => t.screens.applied),
    loadComponent: () => import('./applied/applied-page').then((m) => m.AppliedPage),
  },
  {
    path: 'vacancy/:id',
    // No route title: the page names the tab after the vacancy, and a route title would undo that whenever only the
    // query changes (Compare).
    loadComponent: () => import('./vacancy/vacancy-page').then((m) => m.VacancyPage),
  },
  {
    path: 'companies',
    title: pageTitle((t) => t.screens.companies),
    canDeactivate: [discardUnsavedChanges],
    // Another company is a change of the query only; the form of the open one asks before it goes.
    runGuardsAndResolvers: 'paramsOrQueryParamsChange',
    loadComponent: () => import('./companies/companies-page').then((m) => m.CompaniesPage),
  },
  {
    path: 'settings',
    loadComponent: () => import('./settings/settings-page').then((m) => m.SettingsPage),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'criteria' },
      {
        path: 'proposals',
        title: pageTitle(
          (t) => t.settings.parts.proposals,
          (t) => t.screens.settings,
        ),
        loadComponent: () => import('./settings/proposals-page').then((m) => m.ProposalsPage),
      },
      {
        path: 'criteria',
        title: pageTitle(
          (t) => t.settings.parts.criteria,
          (t) => t.screens.settings,
        ),
        canDeactivate: [discardUnsavedChanges],
        loadComponent: () => import('./settings/criteria-page').then((m) => m.CriteriaPage),
      },
      {
        path: 'sources',
        title: pageTitle(
          (t) => t.settings.parts.sources,
          (t) => t.screens.settings,
        ),
        canDeactivate: [discardUnsavedChanges],
        loadComponent: () => import('./settings/sources-page').then((m) => m.SourcesPage),
      },
      {
        path: 'schedule',
        title: pageTitle(
          (t) => t.settings.parts.schedule,
          (t) => t.screens.settings,
        ),
        canDeactivate: [discardUnsavedChanges],
        loadComponent: () => import('./settings/schedule-page').then((m) => m.SchedulePage),
      },
      {
        path: 'places',
        title: pageTitle(
          (t) => t.settings.parts.places,
          (t) => t.screens.settings,
        ),
        loadComponent: () => import('./settings/places-page').then((m) => m.PlacesPage),
      },
      {
        path: 'export',
        title: pageTitle(
          (t) => t.settings.parts.export,
          (t) => t.screens.settings,
        ),
        loadComponent: () => import('./settings/export-page').then((m) => m.ExportPage),
      },
      {
        path: 'title-rules',
        title: pageTitle(
          (t) => t.settings.parts.titleRules,
          (t) => t.screens.settings,
        ),
        canDeactivate: [discardUnsavedChanges],
        loadComponent: () => import('./settings/title-rules-page').then((m) => m.TitleRulesPage),
      },
      {
        path: 'ai',
        title: pageTitle(
          (t) => t.settings.parts.ai,
          (t) => t.screens.settings,
        ),
        canDeactivate: [discardUnsavedChanges],
        loadComponent: () => import('./settings/ai/ai-page').then((m) => m.AiPage),
      },
      {
        path: 'language',
        title: pageTitle(
          (t) => t.settings.parts.language,
          (t) => t.screens.settings,
        ),
        loadComponent: () => import('./settings/language-page').then((m) => m.LanguagePage),
      },
    ],
  },
  { path: 'vacancies', redirectTo: 'collect/raw' },
  { path: '**', redirectTo: 'digest' },
];

/**
 * The server answers `index.html` for these paths too, so a reload stays on the page (`UiRoutesController`).
 * The app opens on the Digest; a database without settings opens Onboarding instead, outside the shell.
 */
export const routes: Routes = [
  {
    path: 'onboarding',
    title: pageTitle((t) => t.onboarding.title),
    canMatch: [onboardingWhenNeeded],
    loadComponent: () => import('./onboarding/onboarding-page').then((m) => m.OnboardingPage),
  },
  { path: '', canMatch: [appWhenConfigured], children: screens },
];
