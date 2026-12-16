import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Confirm } from './confirm';
import { Question } from './question';

const MERGE: Question = {
  title: 'Merge the two vacancies?',
  text: 'Java Lead (LinkedIn) will be removed.',
  confirm: 'Merge',
};

@Component({
  imports: [Confirm],
  template: `
    <button id="opener" type="button">Merge</button>
    @if (open()) {
      <app-confirm
        [question]="question()"
        (answered)="answers.push($event); open.set(false)"
        (followed)="followed.push($event)"
      />
    }
  `,
})
class Host {
  readonly open = signal(false);
  readonly question = signal(MERGE);
  readonly answers: boolean[] = [];
  readonly followed: string[] = [];
}

describe('Confirm', () => {
  let fixture: ComponentFixture<Host>;
  let element: HTMLElement;

  beforeEach(async () => {
    fixture = TestBed.createComponent(Host);
    element = fixture.nativeElement;
    await fixture.whenStable();
    element.querySelector<HTMLButtonElement>('#opener')!.focus();
  });

  async function ask(question: Question = MERGE): Promise<HTMLDialogElement> {
    fixture.componentInstance.question.set(question);
    fixture.componentInstance.open.set(true);
    await fixture.whenStable();
    return element.querySelector('dialog')!;
  }

  function buttons(dialog: HTMLDialogElement): HTMLButtonElement[] {
    return [...dialog.querySelectorAll('button')];
  }

  it('shows the question and what will happen, with the focus on Cancel', async () => {
    const dialog = await ask();

    expect(dialog.hasAttribute('open')).toBe(true);
    expect(dialog.getAttribute('role')).toBe('alertdialog');
    expect(dialog.querySelector('h2')?.textContent).toBe('Merge the two vacancies?');
    expect(dialog.querySelector('p')?.textContent).toBe('Java Lead (LinkedIn) will be removed.');
    expect(dialog.getAttribute('aria-describedby')).toBe('confirm-text');
    expect(buttons(dialog).map((b) => b.textContent?.trim())).toEqual(['Cancel', 'Merge']);
    expect(document.activeElement).toBe(buttons(dialog)[0]);
  });

  it('names the button that goes back as the question asks', async () => {
    const dialog = await ask({ ...MERGE, cancel: 'Stay' });

    expect(buttons(dialog).map((b) => b.textContent?.trim())).toEqual(['Stay', 'Merge']);
  });

  it('has only the button that goes back when there is nothing to go ahead with', async () => {
    const dialog = await ask({ ...MERGE, confirm: null, cancel: 'Close' });

    expect(buttons(dialog).map((b) => b.textContent?.trim())).toEqual(['Close']);
    expect(document.activeElement).toBe(buttons(dialog)[0]);
  });

  it('goes ahead with its button', async () => {
    buttons(await ask())[1].click();

    expect(fixture.componentInstance.answers).toEqual([true]);
  });

  it('goes ahead once for a double click on its button', async () => {
    const go = buttons(await ask())[1];
    go.dispatchEvent(new MouseEvent('click', { detail: 1, bubbles: true, cancelable: true }));
    go.dispatchEvent(new MouseEvent('click', { detail: 2, bubbles: true, cancelable: true }));

    expect(fixture.componentInstance.answers).toEqual([true]);
  });

  it('answers Cancel with the button and with Esc', async () => {
    buttons(await ask())[0].click();
    const dialog = await ask();
    dialog.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));

    expect(fixture.componentInstance.answers).toEqual([false, false]);
  });

  it('answers Cancel when the browser cancels the dialog', async () => {
    (await ask()).dispatchEvent(new Event('cancel', { cancelable: true }));

    expect(fixture.componentInstance.answers).toEqual([false]);
  });

  it('gives the focus back when the question goes', async () => {
    buttons(await ask())[0].click();
    await fixture.whenStable();

    expect(document.activeElement?.id).toBe('opener');
  });

  it('leaves out the text when there is none', async () => {
    const dialog = await ask({ ...MERGE, text: '' });

    expect(dialog.querySelector('p')).toBeNull();
    expect(dialog.hasAttribute('aria-describedby')).toBe(false);
  });

  it('shows a link after the text that answers Cancel and names its path', async () => {
    const dialog = await ask({
      ...MERGE,
      link: { before: 'Limits are in ', text: 'Settings → AI', after: '.', path: '/settings/ai' },
    });
    const link = dialog.querySelector('a')!;

    expect(link.parentElement?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Limits are in Settings → AI.',
    );
    expect(link.getAttribute('href')).toBe('/settings/ai');
    link.click();

    expect(fixture.componentInstance.answers).toEqual([false]);
    expect(fixture.componentInstance.followed).toEqual(['/settings/ai']);
  });
});
