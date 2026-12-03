/** Numbers of a period (`GET /api/stats`); days of the pipeline (`schedule.zone` of the settings), both ends included. */
export interface Stats {
  readonly from: string;
  readonly to: string;
  /** Without the postings merged into an earlier vacancy: those are `merged`. */
  readonly found: number;
  /** Of the postings stored in the period, those merged into an earlier vacancy now. */
  readonly merged: number;
  readonly fetched: number;
  readonly passedFilters: number;
  readonly filteredOut: number;
  readonly shortlisted: number;
  readonly rejected: number;
  readonly applied: number;
  readonly appliedTotal: number;
  readonly funnel: {
    readonly found: number;
    readonly passedTitle: number;
    readonly fetched: number;
    readonly passedFilters: number;
    readonly shortlisted: number;
    readonly applied: number;
  };
  /** Reject reasons with the label of the latest rejection, most first. */
  readonly rejectReasons: readonly {
    readonly key: string;
    readonly label: string;
    readonly count: number;
  }[];
}
