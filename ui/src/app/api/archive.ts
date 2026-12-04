import { Schemas } from './schemas';

/** What an archive of the export holds: the configuration (a preset) or the whole database. */
export type ArchiveScope = Schemas['ArchiveScope'];

/** How many documents of one collection the archive holds and the database holds now. */
export type CollectionCount = Schemas['CollectionCountResponse'];

/** What an import of the archive would replace (`POST /api/import/preview`); nothing is written. */
export type ImportPreview = Schemas['ImportPreviewResponse'];

/** What the import wrote (`POST /api/import`): by collection, for `config` the companies added. */
export type ImportResult = Schemas['ImportResponse'];

/** The address that downloads an archive; the server names the file. */
export function exportUrl(scope: ArchiveScope): string {
  return `/api/export?scope=${scope}`;
}
