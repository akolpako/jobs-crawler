import { company } from '../review/test-data';
import { formChanges, rebaseForm, toEdit, toForm } from './company-form';

describe('company form', () => {
  it('turns a company into the form and back into a request', () => {
    const form = toForm(
      company({
        aliases: ['Halden', 'HPay'],
        blocked: { reason: 'Consulting' },
        watch: true,
        target: { city: 'Zurich', careersUrl: null },
      }),
    );

    expect(form).toEqual({
      name: 'Halden Pay AG',
      aliases: 'Halden\nHPay',
      blocked: true,
      blockReason: 'Consulting',
      watched: true,
      target: true,
      targetCity: 'Zurich',
      careersUrl: '',
    });
    expect(toEdit({ ...form, aliases: ' Halden \n\nHPay' }, 2)).toEqual({
      name: 'Halden Pay AG',
      aliases: ['Halden', 'HPay'],
      blocked: { reason: 'Consulting' },
      watch: true,
      target: { city: 'Zurich', careersUrl: null },
      version: 2,
    });
  });

  it('puts the changed fields on the stored company and takes its other ones', () => {
    const was = company({ aliases: ['Halden'], version: 1 });
    const mine = { ...toForm(was), name: 'Halden Pay Group', aliases: 'Halden\nHPay' };
    const now = company({ aliases: ['Halden', 'HP'], watch: true, version: 2 });

    expect(rebaseForm(was, mine, now)).toEqual({
      ...toForm(now),
      name: 'Halden Pay Group',
      aliases: 'Halden\nHP\nHPay',
    });
  });

  it('sends no mark that is off and no version for a new company', () => {
    expect(toEdit({ ...toForm(null), name: ' Acme ', blockReason: 'left over' })).toEqual({
      name: 'Acme',
      aliases: [],
      blocked: null,
      watch: false,
      target: null,
    });
  });

  it('counts the fields that differ from the saved company', () => {
    const saved = company();

    expect(formChanges(toForm(saved), saved)).toBe(0);
    expect(formChanges({ ...toForm(saved), blocked: true, blockReason: 'Consulting' }, saved)).toBe(
      2,
    );
    expect(formChanges({ ...toForm(null), name: 'Acme' }, null)).toBe(0);
  });
});
