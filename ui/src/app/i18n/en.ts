/**
 * The texts of the interface in English, by screen and widget. A text with numbers, names or cases is a function of
 * them. The other languages are typed {@link Catalog}, so a missing key or another signature does not build.
 */
export const en = {
  problem: {
    unknown: 'Something went wrong.',
    unreachable: 'The server is not reachable.',
    serverFailed: 'The server failed; its log says why.',
    answered: (status: number) => `The server answered ${status}.`,
  },
  common: {
    loading: 'Loading…',
    retry: 'Retry',
  },
  /** Screens by the first segment of their address. */
  screens: {
    digest: 'Digest',
    collect: 'Collect',
    evaluate: 'Evaluate',
    review: 'Review',
    prepare: 'Prepare',
    applied: 'Applied',
    companies: 'Companies',
    settings: 'Settings',
  },
  titles: {
    app: 'jobs-crawler',
    runs: 'Runs',
    raw: 'Raw vacancies',
    duplicates: 'Duplicates',
  },
  shell: {
    main: 'Main',
    home: 'Jobs crawler, home',
    pipeline: 'Pipeline',
    collectNow: 'Collect now',
    waitForAgent: (n: number) => `${n} wait for the agent`,
    agentIdle: 'The agent works here, nothing waits',
    waitForYou: (n: number) => `${n} wait for you`,
    /** "6 wait for you: 4 places, 2 proposals". */
    waiting: (total: number, parts: string) =>
      `${total} ${total === 1 ? 'waits' : 'wait'} for you: ${parts}`,
    places: (n: number) => `${n} ${n === 1 ? 'place' : 'places'}`,
    proposals: (n: number) => `${n} ${n === 1 ? 'proposal' : 'proposals'}`,
  },
  pipeline: {
    stages: {
      collect: 'Collect',
      evaluate: 'Evaluate',
      review: 'Review',
      prepare: 'Prepare',
      applied: 'Applied',
    },
    waitingForText: (_n: number) => 'waiting for text',
    lastRun: (at: string) => `last run ${at}`,
    droppedByTitle: (n: number) => `${n} dropped by title`,
    byBlockedCompany: (n: number) => `${n} by a blocked company`,
    merged: (n: number) => `${n} merged with an earlier posting`,
    waitingForAgent: (_n: number) => 'waiting for the agent',
    withAgent: (_n: number) => 'with the agent now',
    filteredOut: (n: number) => `${n} filtered out`,
    fresh: (_n: number, groups: string) => (groups ? `new: ${groups}` : 'new'),
    duplicates: (_n: number) => 'possible duplicates',
    watched: (_n: number) => 'on the watch list',
    rejectedByYou: (n: number) => `${n} rejected by you`,
    notStarted: (_n: number) => 'not started',
    inWork: (_n: number) => 'in work',
    ready: (_n: number) => 'ready to apply',
    closed: (n: number) => `${n} closed by the employer`,
    sent: (_n: number) => 'sent',
    thisMonth: (_n: number) => 'this month',
    sourceBlocked: (name: string) => `${name} blocked`,
    sourceEmpty: (name: string) => `${name} found nothing`,
    budgetSpent: (name: string) => `${name} out of budget`,
    sourceFailed: (name: string) => `${name} failed`,
    aSource: 'a source',
    runProblem: 'The last run had a problem',
    evaluationFailed: (error: string) => `Evaluation failed: ${error}`,
    evaluationRunFailed: 'The last evaluation run failed',
    alreadyRunning: 'A collection is already running.',
  },
  unsaved: {
    title: (n: number) => `Discard ${n} unsaved ${n === 1 ? 'change' : 'changes'}?`,
    text: 'They are lost when you leave the page.',
    confirm: 'Discard',
  },
  settings: {
    title: 'Settings',
    search: 'Search',
    data: 'Data',
    general: 'General',
    parts: {
      proposals: 'Proposals',
      criteria: 'Criteria',
      sources: 'Sources',
      titleRules: 'Title filter',
      schedule: 'Schedule',
      places: 'Places',
      export: 'Export / import',
      language: 'Language',
    },
    language: {
      lead: "The language of the interface, of the server's messages and of what the agent writes.",
      card: 'Main language',
      follow: 'Follow the language:',
      followText:
        "the interface, the server's messages, new translations of vacancies, new company briefs, the agent's texts of the evaluation.",
      stay: 'Stay as they are:',
      stayText:
        'saved translations, briefs and evaluations, the texts of vacancies and their quotes, your criteria and the names of places.',
      noSettings:
        'Nothing to choose yet: there are no settings. Import a configuration in Export / import or start the server with a preset.',
      loadFailed: 'Could not read the settings',
      saved: 'Saved.',
      conflict: (detail: string) =>
        `${detail} The page shows the settings as stored now; choose again.`,
    },
  },
  shared: {
    vacancyText: {
      group: 'Language of the text',
      original: 'Original',
      hint: 'Translated by the agent. Quotes are marked in the original.',
      empty: 'No text yet. The next collection downloads it.',
      minus: (label: string) => `(minus: ${label})`,
    },
  },
};

export type Catalog = typeof en;
