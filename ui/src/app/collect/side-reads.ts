import { Read } from '../api/failed-reads';

/** The side of a stage, which reads for itself: the problem line of its view covers these reads too. */
export abstract class SideReads {
  abstract readonly sideReads: readonly Read[];
}
