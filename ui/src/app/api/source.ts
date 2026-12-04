import { Schemas } from './schemas';

export type SourceBadge = Schemas['SourceBadgeBody'];
export type SourceLimits = Schemas['SourceLimitsBody'];

/**
 * Where a source searches. The site gets `query`: the name of the place when it was chosen, kept when the place is
 * renamed or merged.
 */
export type SourceLocation = Schemas['SourceLocationBody'];

/**
 * A source (`GET /api/sources`). The collector searches each keyword in each location; without locations, each
 * keyword without one.
 */
export type SourceConfig = Schemas['SourceBody'];

/** A location as `PUT /api/sources/{id}` takes it: without a query, the server names it after its place once. */
export type SourceLocationEdit = Schemas['SourceLocationUpdate'];

/** What `PUT /api/sources/{id}` takes. */
export type SourceEdit = Schemas['SourceUpdate'];
