import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Confirmation } from '../shared/confirm/confirmation';
import { Question } from '../shared/confirm/question';
import { CATALOGS } from '../i18n/i18n-testing';
import {
  discardQuestion,
  discardUnsavedChanges,
  HasUnsavedChanges,
  unsavedChanges,
} from './unsaved-changes';

@Component({ template: '' })
class Draft implements HasUnsavedChanges {
  readonly edits = signal(0);
  readonly unsavedChanges = unsavedChanges(() => this.edits());
}

@Component({ template: '' })
class Elsewhere {}

describe('unsaved changes', () => {
  let harness: RouterTestingHarness;
  let draft: Draft;
  let answer: boolean;
  let questions: string[];

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'draft', component: Draft, canDeactivate: [discardUnsavedChanges] },
          { path: 'elsewhere', component: Elsewhere },
        ]),
        { provide: Confirmation, useValue: { ask: recordQuestion } },
      ],
    });
    questions = [];
    answer = false;
    harness = await RouterTestingHarness.create();
    draft = await harness.navigateByUrl('/draft', Draft);
  });

  function recordQuestion(question: Question): Promise<boolean> {
    questions.push(question.title);
    return Promise.resolve(answer);
  }

  function url(): string {
    return TestBed.inject(Router).url;
  }

  function closeTab(): BeforeUnloadEvent {
    const event = new Event('beforeunload', { cancelable: true }) as BeforeUnloadEvent;
    window.dispatchEvent(event);
    return event;
  }

  it('leaves without a question when nothing is changed', async () => {
    await harness.navigateByUrl('/elsewhere');

    expect(questions).toEqual([]);
    expect(url()).toBe('/elsewhere');
  });

  it('asks before leaving with changes and stays on Cancel', async () => {
    draft.edits.set(3);

    await harness.navigateByUrl('/elsewhere');

    expect(questions).toEqual(['Discard 3 unsaved changes?']);
    expect(url()).toBe('/draft');
  });

  it('leaves when the user discards the changes', async () => {
    draft.edits.set(1);
    answer = true;

    await harness.navigateByUrl('/elsewhere');

    expect(questions).toEqual(['Discard 1 unsaved change?']);
    expect(url()).toBe('/elsewhere');
  });

  it('lets the browser ask before the tab closes only while there are changes', () => {
    expect(closeTab().defaultPrevented).toBe(false);

    draft.edits.set(2);

    expect(closeTab().defaultPrevented).toBe(true);
  });

  it('stops warning before the tab closes when the page is gone', async () => {
    draft.edits.set(2);
    answer = true;
    await harness.navigateByUrl('/elsewhere');

    expect(closeTab().defaultPrevented).toBe(false);
  });
});

describe('discardQuestion', () => {
  it.each([
    ['ru', 'Уйти со страницы? Не сохранено изменений: 1', 'Остаться', 'Не сохранять'],
    ['de', '1 ungespeicherte Änderung verwerfen?', 'Bleiben', 'Nicht speichern'],
  ] as const)('stays or leaves without saving in %s', (language, title, cancel, confirm) => {
    expect(discardQuestion(1, CATALOGS[language].unsaved)).toEqual({
      title,
      text: CATALOGS[language].unsaved.text,
      cancel,
      confirm,
    });
  });
});
