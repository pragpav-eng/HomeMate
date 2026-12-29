import { AppError } from '../../lib/errors.js';
import { Home } from './model.js';

const MAX_ATTEMPTS = 5;
const LOCK_MS = 15 * 60 * 1000;

const FIELDS = {
  pin: { count: 'failedAttempts', until: 'lockedUntil' },
  recovery: { count: 'recoveryFailedAttempts', until: 'recoveryLockedUntil' },
} as const;

const locked = () => new AppError(429, 'LOCKED', 'Too many wrong tries. Try again in 15 minutes.');

/**
 * Counts a try before checking the secret, so parallel guesses cannot get past
 * the limit. Call `succeeded` when the secret was right.
 */
export async function takeAttempt(homeId: unknown, kind: keyof typeof FIELDS) {
  const { count, until } = FIELDS[kind];
  await Home.updateOne(
    { _id: homeId, [until]: { $lte: new Date() } },
    { [count]: 0, [until]: null },
  );

  const claimed = await Home.findOneAndUpdate(
    { _id: homeId, [until]: null, [count]: { $lt: MAX_ATTEMPTS } },
    { $inc: { [count]: 1 } },
    { returnDocument: 'after' },
  );
  const lock = () =>
    Home.updateOne({ _id: homeId, [until]: null }, { [until]: new Date(Date.now() + LOCK_MS) });
  if (!claimed) {
    await lock();
    throw locked();
  }

  return {
    async failed(error: AppError): Promise<never> {
      if ((claimed[count] ?? 0) >= MAX_ATTEMPTS) {
        await lock();
        throw locked();
      }
      throw error;
    },
    async succeeded(): Promise<void> {
      await Home.updateOne({ _id: homeId }, { [count]: 0, [until]: null });
    },
  };
}
