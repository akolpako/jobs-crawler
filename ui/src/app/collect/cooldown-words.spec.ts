import { blockedWords } from './cooldown-words';
import { source } from './test-data';

describe('blockedWords', () => {
  it('counts the blocks in a row of a source cooling down', () => {
    expect(
      blockedWords(
        source('linkedin', {
          nextRunAt: '2026-11-22T03:10:00Z',
          nextRunReason: 'blocked',
          blockedInARow: 2,
        }),
      ),
    ).toBe('blocked 2× in a row');
  });

  it('says nothing when the interval holds the next run', () => {
    expect(
      blockedWords(
        source('jobsch', { nextRunAt: '2026-11-22T03:10:00Z', nextRunReason: 'interval' }),
      ),
    ).toBeNull();
  });

  it('says nothing when the source may run now', () => {
    expect(blockedWords(source('jobsch'))).toBeNull();
  });
});
