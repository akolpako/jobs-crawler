import { Read } from '../api/failed-reads';

/** The side of a stage, which reads for itself: the problem line of its view covers these reads too. */
export abstract class SideReads {
  abstract readonly sideReads: readonly Read[];

  /** The view has read a run that ended then: the side reads again the numbers it has from before. */
  abstract runEnded(at: number): void;
}
