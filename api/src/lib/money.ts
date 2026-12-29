/**
 * Splits whole paise equally. `memberIds` must already be in join order: the
 * first ones get the extra paise, so the shares always add up to the total.
 */
export function splitEqually<T>(amountPaise: number, memberIds: T[]) {
  const base = Math.floor(amountPaise / memberIds.length);
  const extra = amountPaise % memberIds.length;
  return memberIds.map((membershipId, index) => ({
    membershipId,
    amountPaise: base + (index < extra ? 1 : 0),
  }));
}

export function formatRupees(paise: number): string {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: paise % 100 === 0 ? 0 : 2,
  }).format(paise / 100);
}
