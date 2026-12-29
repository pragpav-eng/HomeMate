import { z } from 'zod';
import { isRealDate } from '../../lib/dates.js';
import { BILL_TYPES } from './model.js';

const id = z.string().regex(/^[a-f0-9]{24}$/, 'Choose a family member');
const date = z.string().refine(isRealDate, 'Choose a valid date');
const requestId = z.uuid('Missing request ID');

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
  repeatsMonthly: z.boolean(),
};

export const createBillSchema = z.object({ ...fields, requestId });
export const updateBillSchema = z.object(fields);

export const payBillSchema = z.object({
  requestId,
  paidBy: id,
  paidOn: date,
  /** Who shares the cost. Empty means do not split. */
  splitBetween: z.array(id).max(50).default([]),
});

export const undoSchema = z.object({ confirm: z.boolean().default(false) });

export type BillInput = z.infer<typeof updateBillSchema>;
export type PayInput = z.infer<typeof payBillSchema>;
