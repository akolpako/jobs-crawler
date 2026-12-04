import { Schemas } from './schemas';

/** Numbers of a period (`GET /api/stats`); days of the pipeline (`schedule.zone` of the settings), both ends included. */
export type Stats = Schemas['StatsResponse'];
