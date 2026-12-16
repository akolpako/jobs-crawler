/** A question before something that cannot be taken back. */
export interface Question {
  /** The question itself, such as "Merge the two vacancies?". */
  readonly title: string;
  /** What will happen; empty for none. */
  readonly text: string;
  /** The label of the button that goes ahead, such as "Merge"; `null` when there is nothing to go ahead with. */
  readonly confirm: string | null;
  /** A line after the text with a link that answers Cancel and opens a screen; none when not given. */
  readonly link?: QuestionLink;
  /** The label of the button that goes back; Cancel when not given. */
  readonly cancel?: string;
}

/** A line of a question with a link in it: `before`, the link `text` to `path`, `after`. */
export interface QuestionLink {
  readonly before: string;
  readonly text: string;
  readonly after: string;
  /** The path of the screen in the app, such as `/settings/ai`. */
  readonly path: string;
}
