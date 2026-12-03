/** One page of a list; `page` is zero-based, `total` counts items on all pages. */
export interface Page<T> {
  readonly items: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly total: number;
}
