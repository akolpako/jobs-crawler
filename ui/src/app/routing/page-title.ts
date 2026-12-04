import { inject } from '@angular/core';
import { ResolveFn } from '@angular/router';
import { Catalog } from '../i18n/en';
import { I18n } from '../i18n/i18n';

/**
 * The title of a page's tab in the language of the interface, from the page to the app: `Runs · Collect ·
 * jobs-crawler`. A change of the language shows in the tab at the next navigation.
 */
export function pageTitle(...parts: readonly ((t: Catalog) => string)[]): ResolveFn<string> {
  return () => {
    const t = inject(I18n).t();
    return [...parts.map((part) => part(t)), t.titles.app].join(' · ');
  };
}
