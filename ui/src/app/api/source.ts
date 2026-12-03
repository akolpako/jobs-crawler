export interface SourceBadge {
  readonly name: string;
  readonly letter: string;
  /** CSS hex colour. */
  readonly color: string;
}

export interface SourceLimits {
  /** Result pages read per search, that is per keyword and location. */
  readonly pagesPerQuery: number;
  readonly textsPerRun: number;
  readonly pauseMs: number;
  /** `0` turns the check off. */
  readonly minIntervalMinutes: number;
  readonly requestsPerDay: number;
}

/**
 * Where a source searches. The site gets `query`: the name of the place when it was chosen, kept when the place is
 * renamed or merged.
 */
export interface SourceLocation {
  readonly query: string;
  /** `null` for a location not linked to a place. */
  readonly placeId: string | null;
}

/**
 * A source (`GET /api/sources`). The collector searches each keyword in each location; without locations, each
 * keyword without one.
 */
export interface SourceConfig {
  readonly id: string;
  readonly enabled: boolean;
  readonly keywords: readonly string[];
  readonly locations: readonly SourceLocation[];
  readonly limits: SourceLimits;
  /** Whether the server has an adapter for it; one without is never collected and cannot be changed. */
  readonly adapter: boolean;
  /** `null` when the source has no adapter. */
  readonly badge: SourceBadge | null;
  /** Requests reserved today; reserved ones count as spent. */
  readonly requestsToday: number;
  /** When the next run may send requests; `null` when it may run now. ISO instant. */
  readonly nextRunAt: string | null;
  /**
   * What holds the next run until `nextRunAt`: `interval` (`limits.minIntervalMinutes`) or `blocked` (the cooldown
   * after blocks in a row); `null` when it may run now.
   */
  readonly nextRunReason: 'interval' | 'blocked' | null;
  /** Attempts in a row the site blocked, for `blocked`; `null` otherwise. */
  readonly blockedInARow: number | null;
  /** When the limits were last reset by hand; `null` when they never were. ISO instant. */
  readonly limitsResetAt: string | null;
  readonly version: number;
}

/** A location as `PUT /api/sources/{id}` takes it: without a query, the server names it after its place once. */
export interface SourceLocationEdit {
  readonly query?: string;
  readonly placeId: string | null;
}

/** What `PUT /api/sources/{id}` takes. */
export interface SourceEdit {
  readonly enabled: boolean;
  readonly keywords: readonly string[];
  readonly locations: readonly SourceLocationEdit[];
  readonly limits: SourceLimits;
  /** The version read; an older one is refused with 409. */
  readonly version: number;
}
