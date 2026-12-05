/** Dollars with two decimals, as Anthropic bills them: `$0.31`; `—` when the server cannot price it. */
export function usd(amount: number | null): string {
  if (amount === null) return '—';
  if (amount > 0 && amount < 0.005) return '<$0.01';
  return `$${amount.toFixed(2)}`;
}
