import { briefsLackWebSearch } from './briefs-off';
import { Run } from './run';

function run(briefs: number, problem: string | null = null, briefsSkipped = 0): Run {
  const tasks = [{ task: 'company_briefs', problem }];
  return { builtIn: { briefs, briefsSkipped, tasks } } as unknown as Run;
}

const AGENT = { builtIn: null } as unknown as Run;

describe('briefsLackWebSearch', () => {
  it('holds when the latest run that had briefs to write could not search', () => {
    expect(briefsLackWebSearch([AGENT, run(0), run(0, 'web_search_unavailable'), run(2)])).toBe(
      true,
    );
  });

  it('does not hold once a later run wrote a brief', () => {
    expect(briefsLackWebSearch([run(1), run(0, 'web_search_unavailable')])).toBe(false);
  });

  it('does not hold once a later run failed its briefs for another reason', () => {
    expect(briefsLackWebSearch([run(0, null, 1), run(0, 'web_search_unavailable')])).toBe(false);
  });

  it('does not hold without a built-in run', () => {
    expect(briefsLackWebSearch([AGENT])).toBe(false);
  });
});
