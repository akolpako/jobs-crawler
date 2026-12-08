import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';

/** The size of a file as people read it: `184 KB`, `2.4 MB`, in the words and numbers of the language. */
export function fileSize(w: Catalog['cv'], f: Formats, bytes: number): string {
  if (bytes < 1024 * 1024) return w.kilobytes(Math.max(1, Math.round(bytes / 1024)));
  const megabytes = new Intl.NumberFormat(f.locale, { maximumFractionDigits: 1 }).format(
    bytes / (1024 * 1024),
  );
  return w.megabytes(megabytes);
}
