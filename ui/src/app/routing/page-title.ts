import { effect, inject, Injectable, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import {
  ActivatedRouteSnapshot,
  ResolveFn,
  RouterStateSnapshot,
  TitleStrategy,
} from '@angular/router';
import { Catalog } from '../i18n/en';
import { I18n } from '../i18n/i18n';

type TitlePart = (t: Catalog) => string;

/** The parts of each title made by {@link pageTitle}, so the tab can be named again in another language. */
const PARTS = new WeakMap<object, readonly TitlePart[]>();

function titleIn(t: Catalog, parts: readonly TitlePart[]): string {
  return [...parts.map((part) => part(t)), t.titles.app].join(' · ');
}

/** The title of a page's tab in the language of the interface, from the page to the app: `Runs · Collect · jobs-crawler`. */
export function pageTitle(...parts: readonly TitlePart[]): ResolveFn<string> {
  const resolve: ResolveFn<string> = () => titleIn(inject(I18n).t(), parts);
  PARTS.set(resolve, parts);
  return resolve;
}

/**
 * Names the tab after the route and names it again as soon as the language changes. A route without a title leaves
 * the tab to its page.
 */
@Injectable({ providedIn: 'root' })
export class LanguageTitleStrategy extends TitleStrategy {
  private readonly title = inject(Title);
  private readonly t = inject(I18n).t;
  private readonly parts = signal<readonly TitlePart[] | null>(null);

  constructor() {
    super();
    effect(() => {
      const parts = this.parts();
      if (parts) this.title.setTitle(titleIn(this.t(), parts));
    });
  }

  override updateTitle(snapshot: RouterStateSnapshot): void {
    const parts = titleParts(snapshot.root);
    this.parts.set(parts);
    if (parts) {
      this.title.setTitle(titleIn(this.t(), parts));
      return;
    }
    const title = this.buildTitle(snapshot);
    if (title !== undefined) this.title.setTitle(title);
  }
}

/** The parts of the title of the deepest route that has one; `null` when it is not made by {@link pageTitle}. */
function titleParts(root: ActivatedRouteSnapshot): readonly TitlePart[] | null {
  let found: readonly TitlePart[] | null = null;
  for (let route: ActivatedRouteSnapshot | null = root; route; route = route.firstChild) {
    const title = route.routeConfig?.title;
    if (title !== undefined)
      found = typeof title === 'function' ? (PARTS.get(title) ?? null) : null;
  }
  return found;
}
