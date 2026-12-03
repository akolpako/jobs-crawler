import { TestBed } from '@angular/core/testing';
import { Confirmation } from './confirmation';
import { Question } from './question';

const DISCARD: Question = { title: 'Discard 2 unsaved changes?', text: '', confirm: 'Discard' };
const MERGE: Question = { title: 'Merge the two vacancies?', text: '', confirm: 'Merge' };

describe('Confirmation', () => {
  let confirmation: Confirmation;

  beforeEach(() => {
    confirmation = TestBed.inject(Confirmation);
  });

  it('holds the question until it is answered', async () => {
    const answer = confirmation.ask(DISCARD);

    expect(confirmation.question()).toEqual(DISCARD);
    confirmation.answer(true);

    expect(await answer).toBe(true);
    expect(confirmation.question()).toBeNull();
  });

  it('answers an open question with Cancel when another one comes', async () => {
    const first = confirmation.ask(DISCARD);
    const second = confirmation.ask(MERGE);

    expect(await first).toBe(false);
    expect(confirmation.question()).toEqual(MERGE);
    confirmation.answer(false);
    expect(await second).toBe(false);
  });

  it('ignores an answer without a question', () => {
    confirmation.answer(true);

    expect(confirmation.question()).toBeNull();
  });
});
