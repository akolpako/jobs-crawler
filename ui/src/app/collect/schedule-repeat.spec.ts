import { readRepeat, Repeat, repeatCron } from './schedule-repeat';

describe('schedule repeat', () => {
  it.each<[string, Repeat]>([
    ['0 30 6 * * *', { kind: 'daily', at: '06:30', every: 6, cron: '0 30 6 * * *' }],
    ['0 0 7 * * MON-FRI', { kind: 'weekdays', at: '07:00', every: 6, cron: '0 0 7 * * MON-FRI' }],
    ['0 0 */4 * * *', { kind: 'hours', at: '06:00', every: 4, cron: '0 0 */4 * * *' }],
    ['0 0 7 * * MON,WED', { kind: 'custom', at: '06:00', every: 6, cron: '0 0 7 * * MON,WED' }],
  ])('reads %s as its choice and builds it back', (cron, repeat) => {
    expect(readRepeat(cron)).toEqual(repeat);
    expect(repeatCron(repeat)).toBe(cron);
  });

  it.each(['0 0 */5 * * *', '0 60 7 * * *', '0 0 24 * * *', '30 0 7 * * *'])(
    'reads %s as custom',
    (cron) => {
      expect(readRepeat(cron).kind).toBe('custom');
    },
  );

  it('builds no cron of a day without its time', () => {
    expect(repeatCron({ kind: 'weekdays', at: '', every: 6, cron: '' })).toBe('');
  });

  it('reads the question mark of a daily cron as every day', () => {
    expect(readRepeat('0 30 6 * * ?').kind).toBe('daily');
  });
});
