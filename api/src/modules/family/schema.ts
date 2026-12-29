import { z } from 'zod';
import { RELATIONS } from './model.js';

const familyName = z
  .string()
  .trim()
  .min(3, 'Family name must be at least 3 letters')
  .max(40, 'Family name is too long');

const who = {
  familyName,
  relation: z.enum(RELATIONS, 'Choose who you are'),
  name: z.string().trim().max(30, 'Name is too long').default(''),
};

const pin = z.string().regex(/^\d{6}$/, 'PIN must be 6 digits');

/** 111111, 123456, 654321 and the like are guessed first. */
function isEasyPin(value: string): boolean {
  return /^(\d)\1+$/.test(value) || '01234567890'.includes(value) || '09876543210'.includes(value);
}

const newPin = pin.refine((value) => !isEasyPin(value), 'Choose a PIN that is harder to guess');

export const createFamilySchema = z.object({ ...who, pin: newPin });
export const joinFamilySchema = z.object({ ...who, pin });
export const resetPinSchema = z.object({
  ...who,
  recoveryCode: z.string().min(1, 'Enter your recovery code').max(40),
  newPin,
});
export const joinStatusSchema = z.object({ requestToken: z.string().min(1).max(500) });
export const refreshSchema = z.object({ refreshToken: z.string().min(1).max(200) });
