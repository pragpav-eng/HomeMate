import { z } from 'zod';
import { isRealDate } from '../../lib/dates.js';
import { BILL_TYPES, PAYMENT_METHODS } from './model.js';
import { FREQUENCIES } from './recurrence.js';

const id = z.string().regex(/^[a-f0-9]{24}$/, 'Choose a family member');
const date = z.string().refine(isRealDate, 'Choose a valid date');
const requestId = z.uuid('Missing request ID');

const UPI_ID = /^[\w.-]{2,}@[a-zA-Z]{2,}$/;

/** Only https links and UPI IDs: nothing else is ever opened on a phone. */
const payTo = z
  .string()
  .trim()
  .max(200, 'Payment link is too long')
  .refine(
    (value) => value === '' || UPI_ID.test(value) || /^https:\/\/[^\s/]+\.[^\s]+$/.test(value),
    'Enter a UPI ID like name@bank, or a link starting with https://',
  );

const fields = {
  type: z.enum(BILL_TYPES, 'Choose a bill type'),
  name: z.string().trim().min(1, 'Enter a name').max(40, 'Name is too long'),
  amountPaise: z
    .number()
    .int('Enter a valid amount')
    .positive('Enter an amount above zero')
    .max(1_000_000_000, 'Amount is too large'),
  dueDate: date,
  assignedTo: id.nullable(),
  frequency: z.enum(FREQUENCIES, 'Choose how often'),
  everyDays: z.number().int().min(0).max(365, 'Choose 365 days or fewer').default(0),
  notes: z.string().trim().max(200, 'Notes are too long').default(''),
  payTo: payTo.default(''),
};

const needsDays = (bill: { frequency: string; everyDays: number }) =>
  bill.frequency !== 'custom' || bill.everyDays >= 1;
const daysMessage = { message: 'Enter how many days between bills' };

export const createBillSchema = z.object({ ...fields, requestId }).refine(needsDays, daysMessage);
export const updateBillSchema = z.object(fields).refine(needsDays, daysMessage);

export const payBillSchema = z.object({
  requestId,
  paidBy: id,
  paidOn: date,
  method: z.enum(PAYMENT_METHODS, 'Choose how it was paid').default('cash'),
  /** A small JPEG photo, base64. */
  receipt: z.base64('Could not read the photo').max(1_400_000, 'The photo is too large').optional(),
  /** Who shares the cost. Empty means do not split. */
  splitBetween: z.array(id).max(50).default([]),
});

export const undoSchema = z.object({ confirm: z.boolean().default(false) });

export type BillInput = z.infer<typeof updateBillSchema>;
export type PayInput = z.infer<typeof payBillSchema>;
