import type { z } from 'zod';
import { AppError } from './errors.js';

export function parse<T extends z.ZodType>(schema: T, input: unknown): z.infer<T> {
  const result = schema.safeParse(input);
  if (!result.success) {
    throw new AppError(400, 'INVALID_INPUT', result.error.issues[0]?.message ?? 'Invalid input');
  }
  return result.data;
}
