/** `title_rejected` reads as `Title rejected`. */
export function keyLabel(key: string): string {
  const words = key.replaceAll('_', ' ');
  return words.charAt(0).toUpperCase() + words.slice(1);
}
