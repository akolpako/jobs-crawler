import { Routes } from '@angular/router';
import { discardUnsavedChanges } from './routing/unsaved-changes';

/**
 * The server answers `index.html` for these paths too, so a reload stays on the page (`UiRoutesController`).
 * The app opens on the Digest.
 */
export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'digest' },
  {
    path: 'digest',
    title: 'Digest · jobs-crawler',
    loadComponent: () => import('./digest/digest-page').then((m) => m.DigestPage),
  },
  {
    path: 'collect',
    loadComponent: () => import('./collect/collect-page').then((m) => m.CollectPage),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'runs' },
      {
        path: 'runs',
        title: 'Runs · Collect · jobs-crawler',
        loadComponent: () => import('./collect/runs-page').then((m) => m.RunsPage),
      },
      {
        path: 'raw',
        title: 'Raw vacancies · Collect · jobs-crawler',
        loadComponent: () => import('./collect/raw-page').then((m) => m.RawPage),
      },
      {
        path: 'duplicates',
        title: 'Duplicates · Collect · jobs-crawler',
        loadComponent: () => import('./collect/duplicates-page').then((m) => m.DuplicatesPage),
      },
    ],
  },
  {
    path: 'evaluate',
    title: 'Evaluate · jobs-crawler',
    loadComponent: () => import('./evaluate/evaluate-page').then((m) => m.EvaluatePage),
  },
  {
    path: 'review',
    title: 'Review · jobs-crawler',
    loadComponent: () => import('./review/review-page').then((m) => m.ReviewPage),
  },
  {
    path: 'prepare',
    title: 'Prepare · jobs-crawler',
    loadComponent: () => import('./prepare/prepare-page').then((m) => m.PreparePage),
  },
  {
    path: 'applied',
    title: 'Applied · jobs-crawler',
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
    title: 'Companies · jobs-crawler',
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
        title: 'Proposals · Settings · jobs-crawler',
        loadComponent: () => import('./settings/proposals-page').then((m) => m.ProposalsPage),
      },
      {
        path: 'criteria',
        title: 'Criteria · Settings · jobs-crawler',
        canDeactivate: [discardUnsavedChanges],
        loadComponent: () => import('./settings/criteria-page').then((m) => m.CriteriaPage),
      },
      {
        path: 'sources',
        title: 'Sources · Settings · jobs-crawler',
        canDeactivate: [discardUnsavedChanges],
        loadComponent: () => import('./settings/sources-page').then((m) => m.SourcesPage),
      },
      {
        path: 'schedule',
        title: 'Schedule · Settings · jobs-crawler',
        canDeactivate: [discardUnsavedChanges],
        loadComponent: () => import('./settings/schedule-page').then((m) => m.SchedulePage),
      },
      {
        path: 'places',
        title: 'Places · Settings · jobs-crawler',
        loadComponent: () => import('./settings/places-page').then((m) => m.PlacesPage),
      },
      {
        path: 'export',
        title: 'Export / import · Settings · jobs-crawler',
        loadComponent: () => import('./settings/export-page').then((m) => m.ExportPage),
      },
      {
        path: 'title-rules',
        title: 'Title filter · Settings · jobs-crawler',
        canDeactivate: [discardUnsavedChanges],
        loadComponent: () => import('./settings/title-rules-page').then((m) => m.TitleRulesPage),
      },
    ],
  },
  { path: 'vacancies', redirectTo: 'collect/raw' },
  { path: '**', redirectTo: 'digest' },
];
