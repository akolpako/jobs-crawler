import { signal } from '@angular/core';
import { en } from '../i18n/en';
import { failedReads, readList } from './failed-reads';

function read(error: unknown) {
  const failure = signal(error);
  const reload = vi.fn();
  return { error: failure, reload };
}

describe('failedReads', () => {
  it('says the first failure and sends exactly the failed reads again', () => {
    const [good, first, second] = [read(undefined), read(new Error()), read(new Error())];
    const failed = failedReads(
      () => en.problem,
      () => [good, first, second],
    );

    failed.retry();

    expect(failed.message()).toBe(en.problem.unknown);
    expect(good.reload).not.toHaveBeenCalled();
    expect(first.reload).toHaveBeenCalledOnce();
    expect(second.reload).toHaveBeenCalledOnce();
  });

  it('says nothing while no read failed', () => {
    const failed = failedReads(
      () => en.problem,
      () => [read(undefined)],
    );

    expect(failed.message()).toBeNull();
  });
});

describe('readList', () => {
  it('gives no items for a read without a value, which would throw on reading it', () => {
    const failed = {
      hasValue: () => false,
      value: (): string[] => {
        throw new Error('The resource failed');
      },
    };

    expect(readList(failed)).toEqual([]);
  });
});
