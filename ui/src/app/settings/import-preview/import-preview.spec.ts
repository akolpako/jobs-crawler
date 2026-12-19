import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ImportPreview as Preview } from '../../api/archive';
import { expectBusy } from '../../api/write-testing';
import { CONFIG_PREVIEW, FULL_PREVIEW, SITE_NAMES } from '../archive-testing';
import { ImportPreview } from './import-preview';

describe('ImportPreview', () => {
  let fixture: ComponentFixture<ImportPreview>;
  let element: HTMLElement;

  function render(preview: Preview, extra: { busy?: boolean; error?: string } = {}): void {
    fixture = TestBed.createComponent(ImportPreview);
    fixture.componentRef.setInput('preview', preview);
    fixture.componentRef.setInput('busy', extra.busy ?? false);
    fixture.componentRef.setInput('error', extra.error ?? null);
    fixture.detectChanges();
    element = fixture.nativeElement;
  }

  function words(part: Element | null): string {
    return part?.textContent?.replace(/\s+/g, ' ').trim() ?? '';
  }

  function rows(): string[][] {
    return [...element.querySelectorAll('tbody tr')].map((row) =>
      [...row.querySelectorAll('td')].map((cell) => words(cell)),
    );
  }

  function button(text: string): HTMLButtonElement {
    const found = [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => words(b) === text,
    );
    if (!found) throw new Error(`No button ${text}`);
    return found;
  }

  it('counts a whole database against what is stored and says it replaces everything', () => {
    render(FULL_PREVIEW);

    expect(words(element.querySelector('.kind'))).toMatch(
      /^Whole database · exported 20 Nov 2026, .* · schema 4$/,
    );
    expect(words(element.querySelector('.what'))).toContain('Replaces the whole database.');
    expect([...element.querySelectorAll('th')].map((th) => words(th))).toEqual([
      'Collection',
      'In the file',
      'Stored now',
    ]);
    expect(rows()).toEqual([
      ['Vacancies', '1 204', '1 311'],
      ['Runs', '214', '236'],
      ['Companies', '312', '330'],
      ['Towns', '13 200', '13 200'],
    ]);
    expect(button('Replace the database…').disabled).toBe(false);
  });

  it('says what a configuration does to each part, in its own column and under the name', () => {
    render(CONFIG_PREVIEW);

    expect(words(element.querySelector('.kind'))).toBe('Configuration · schema 4');
    expect(words(element.querySelector('.what'))).toBe(
      'Imports the configuration. Vacancies, runs and places stay as they are.',
    );
    expect(rows()[2]).toEqual([
      'Criteria versions saved as version 8; 86 evaluated vacancies are evaluated again',
      '1',
      '7',
      'saved as version 8; 86 evaluated vacancies are evaluated again',
    ]);
    expect(words(element.querySelector('th.wide'))).toBe('What happens');
  });

  it.each([CONFIG_PREVIEW, FULL_PREVIEW])(
    'names above the table the sites a $scope import switches on',
    (preview) => {
      render({ ...preview, switchedOnSources: ['jobsch', 'linkedin'], scheduleEnabled: true });
      fixture.componentRef.setInput('sourceNames', SITE_NAMES);
      fixture.detectChanges();

      const notice = element.querySelector('.what + .switched-on');
      expect(words(notice)).toBe(
        'The import switches on jobs.ch and LinkedIn. They will be collected on the schedule by themselves.',
      );
      expect(notice?.classList).toContain('notice-warn');
    },
  );

  it('has no notice of sites when the import switches on none', () => {
    render({ ...CONFIG_PREVIEW, scheduleEnabled: true });

    expect(element.querySelector('.switched-on')).toBeNull();
  });

  it('presses nothing while the import runs', () => {
    render(FULL_PREVIEW, { busy: true });

    expectBusy(button('Cancel'), button('Replacing…'));
    expect(words(element.querySelector('[role=status]'))).toBe(
      'Importing. Keep this page open until it is done.',
    );
  });

  it('shows why the import did not go through', () => {
    render(FULL_PREVIEW, {
      error: 'A collection is already running: runs run-1. Nothing was changed.',
    });

    expect(words(element.querySelector('[role=alert]'))).toBe(
      'A collection is already running: runs run-1. Nothing was changed.',
    );
  });

  it('asks to go on or to cancel', () => {
    render(CONFIG_PREVIEW);
    const asked: string[] = [];
    fixture.componentInstance.confirmed.subscribe(() => asked.push('confirmed'));
    fixture.componentInstance.cancelled.subscribe(() => asked.push('cancelled'));

    button('Import the configuration…').click();
    button('Cancel').click();

    expect(asked).toEqual(['confirmed', 'cancelled']);
  });
});
