import { Run } from './run';

/**
 * Whether the built-in evaluation writes no briefs for want of a web search: the latest run of it that had briefs to
 * write ended them so. A run without a company that needed one says nothing about the search. Runs latest first.
 */
export function briefsLackWebSearch(runs: readonly Run[]): boolean {
  for (const { builtIn } of runs) {
    if (builtIn === null) continue;
    const problem = builtIn.tasks.find((task) => task.task === 'company_briefs')?.problem;
    if (problem === 'web_search_unavailable') return true;
    if (builtIn.briefs > 0 || builtIn.briefsSkipped > 0) return false;
  }
  return false;
}
