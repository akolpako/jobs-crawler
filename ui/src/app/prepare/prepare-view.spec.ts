import { en } from '../i18n/en';
import { ru } from '../i18n/ru';
import { detail } from '../review/test-data';
import { applyQuestion, outcomeText } from './prepare-view';

const PREPARED = detail({
  role: 'Tech Lead Payments',
  company: 'Halden Pay AG',
  preparation: {
    notePath: 'applications/halden/note.md',
    files: [{ kind: 'cv', path: 'applications/halden/cv.pdf' }],
    cvCheck: null,
    startedAt: '2026-11-20T08:00:00Z',
  },
});

describe('the words of Prepare', () => {
  it('asks before Mark applied with the files counted', () => {
    expect(applyQuestion(en, PREPARED)).toEqual({
      title: 'Mark as applied?',
      text: 'Tech Lead Payments at Halden Pay AG moves to Applied with today as the day it was sent and its two files. This cannot be taken back.',
      confirm: 'Mark applied',
    });
  });

  it('asks in Russian with the files in the form of the number', () => {
    expect([
      applyQuestion(ru, PREPARED).text,
      outcomeText(ru.prepare, { kind: 'rejected', label: 'Language', started: true }),
    ]).toEqual([
      '«Tech Lead Payments» в Halden Pay AG переходит в Отклики с сегодняшним днём отправки вместе с файлами (2 файла). Это нельзя отменить.',
      'Отклонена: language.',
    ]);
  });
});
