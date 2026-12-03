import { scheduleWords } from './schedule-words';

describe('scheduleWords', () => {
  const zone = 'Europe/Zurich';

  it('spells out a daily cron and the next run later today', () => {
    expect(
      scheduleWords({ enabled: true, cron: '0 0 7 * * *', zone }, new Date('2026-11-16T05:00:00Z')),
    ).toEqual({ runs: 'every day at 07:00', next: 'today 07:00' });
  });

  it('moves the next run to tomorrow once the time passed in the zone of the schedule', () => {
    expect(
      scheduleWords(
        { enabled: true, cron: '0 30 6 * * ?', zone },
        new Date('2026-11-16T06:00:00Z'),
      ),
    ).toEqual({ runs: 'every day at 06:30', next: 'tomorrow 06:30' });
  });

  it('has no next run while the schedule is off', () => {
    expect(
      scheduleWords({ enabled: false, cron: '0 0 7 * * *', zone }, new Date()).next,
    ).toBeNull();
  });

  it('spells out a weekday cron and the next run on Monday after a Friday evening', () => {
    expect(
      scheduleWords(
        { enabled: true, cron: '0 0 7 * * MON-FRI', zone },
        new Date('2026-11-20T18:00:00Z'),
      ),
    ).toEqual({ runs: 'Monday to Friday at 07:00', next: 'Monday 07:00' });
  });

  it('runs a weekday cron later on a weekday', () => {
    expect(
      scheduleWords(
        { enabled: true, cron: '0 0 7 * * MON-FRI', zone },
        new Date('2026-11-16T05:00:00Z'),
      ).next,
    ).toBe('today 07:00');
  });

  it('spells out an hourly cron with its hours and the next of them', () => {
    expect(
      scheduleWords(
        { enabled: true, cron: '0 0 */6 * * *', zone },
        new Date('2026-11-16T13:30:00Z'),
      ),
    ).toEqual({ runs: 'every 6 hours (00:00, 06:00, 12:00, 18:00)', next: 'today 18:00' });
  });

  it('moves the next hourly run to midnight after the last one of the day', () => {
    expect(
      scheduleWords(
        { enabled: true, cron: '0 0 */2 * * *', zone },
        new Date('2026-11-16T22:30:00Z'),
      ),
    ).toEqual({ runs: 'every 2 hours from 00:00', next: 'tomorrow 00:00' });
  });

  it('has no next run in a time zone the browser does not know', () => {
    expect(
      scheduleWords({ enabled: true, cron: '0 0 7 * * *', zone: 'Europe/Zur' }, new Date()).next,
    ).toBeNull();
  });

  it('shows any other cron as it is', () => {
    expect(scheduleWords({ enabled: true, cron: '0 0 7 * * MON,WED', zone }, new Date())).toEqual({
      runs: 'cron 0 0 7 * * MON,WED',
      next: null,
    });
  });
});
