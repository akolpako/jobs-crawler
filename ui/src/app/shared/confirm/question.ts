/** A question before something that cannot be taken back. */
export interface Question {
  /** The question itself, such as "Merge the two vacancies?". */
  readonly title: string;
  /** What will happen; empty for none. */
  readonly text: string;
  /** The label of the button that goes ahead, such as "Merge". */
  readonly confirm: string;
  /** The label of the button that goes back; Cancel when not given. */
  readonly cancel?: string;
}
