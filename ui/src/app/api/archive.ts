/** What an archive of the export holds: the configuration (a preset) or the whole database. */
export type ArchiveScope = 'config' | 'full';

/** How many documents of one collection the archive holds and the database holds now. */
export interface CollectionCount {
  readonly collection: string;
  readonly archive: number;
  readonly stored: number;
}

/** What an import of the archive would replace (`POST /api/import/preview`); nothing is written. */
export interface ImportPreview {
  readonly scope: ArchiveScope;
  readonly schemaVersion: number;
  /** As the manifest gives it; `null` when it gives none. */
  readonly exportedAt: string | null;
  /** In the order of the export. */
  readonly collections: readonly CollectionCount[];
  /** Evaluated vacancies a `config` import sends back to the checks; 0 for `full`. */
  readonly reevaluation: number;
}

/** What the import wrote (`POST /api/import`): by collection, for `config` the companies added. */
export interface ImportResult {
  readonly scope: ArchiveScope;
  readonly schemaVersion: number;
  readonly written: Readonly<Record<string, number>>;
}

/** The address that downloads an archive; the server names the file. */
export function exportUrl(scope: ArchiveScope): string {
  return `/api/export?scope=${scope}`;
}
