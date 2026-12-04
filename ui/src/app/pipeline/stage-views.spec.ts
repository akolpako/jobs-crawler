import { PIPELINE } from './test-data';
import { stageViews } from './stage-views';
import { ru } from '../i18n/ru';
import { de } from '../i18n/de';

describe('stageViews', () => {
  const views = stageViews(PIPELINE, () => '16 Nov 2026, 06:00');

  it('keeps the pipeline order with names and links', () => {
    expect(views.map((view) => [view.name, view.link])).toEqual([
      ['Collect', '/collect'],
      ['Evaluate', '/evaluate'],
      ['Review', '/review'],
      ['Prepare', '/prepare'],
      ['Applied', '/applied'],
    ]);
  });

  it('says what went wrong at Collect and which source it collects from', () => {
    const collect = views[0];

    expect(collect.problem).toBe('LinkedIn blocked, swissdevjobs failed, jobs.ch found nothing');
    expect(collect.source).toEqual({ letter: 'J', color: '#e30613' });
    expect(collect.startable).toBe(true);
    expect(collect.facts).toEqual([
      { count: 14, text: 'waiting for text' },
      { text: 'last run 16 Nov 2026, 06:00' },
    ]);
    expect(collect.drop).toBe('187 dropped by title, 2 by a blocked company');
  });

  it('counts what waits for the agent and for the user', () => {
    expect(views.map((view) => [view.waitingForAgent, view.waitingForUser])).toEqual([
      [null, 0],
      [9, 0],
      [null, 6],
      [2, 1],
      [null, 0],
    ]);
  });

  it('spells out the groups of Review from the data', () => {
    expect(views[2].facts[0]).toEqual({ count: 6, text: 'new: A 2, B 3, C 1' });
  });

  it('names the groups of Review in the language of the interface', () => {
    const pipeline = {
      ...PIPELINE,
      review: { ...PIPELINE.review, byGroup: { green: 12000, yellow: 2 } },
    };
    const fresh = (words: typeof ru.pipeline) =>
      stageViews(pipeline, () => '', words)[2].facts[0].text;

    expect(fresh(ru.pipeline)).toBe('новые: зелёные 12\u00a0000, жёлтые 2');
    expect(fresh(de.pipeline)).toBe('neu: grün 12.000, gelb 2');
  });

  it('counts postings merged with an earlier one among those dropped at Collect', () => {
    const merged = stageViews(
      { ...PIPELINE, collect: { ...PIPELINE.collect, merged: 3 } },
      () => '',
    );

    expect(merged[0].drop).toBe(
      '187 dropped by title, 2 by a blocked company, 3 merged with an earlier posting',
    );
  });

  it('counts the possible duplicates apart from the new vacancies of Review', () => {
    const review = stageViews(
      { ...PIPELINE, review: { ...PIPELINE.review, waitingForUser: 8, duplicates: 2 } },
      () => '',
    )[2];

    expect(review.waitingForUser).toBe(8);
    expect(review.facts.slice(0, 2)).toEqual([
      { count: 6, text: 'new: A 2, B 3, C 1' },
      { count: 2, text: 'possible duplicates' },
    ]);
  });

  it('has no problem and no source at rest', () => {
    const rest = stageViews(
      { ...PIPELINE, collect: { ...PIPELINE.collect, running: false, problem: false } },
      () => '',
    )[0];

    expect(rest.problem).toBeNull();
    expect(rest.source).toBeNull();
  });
});
