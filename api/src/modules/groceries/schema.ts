import { z } from 'zod';
import { isRealDate } from '../../lib/dates.js';
import { CATEGORIES, UNITS } from './model.js';

const id = z.string().regex(/^[a-f0-9]{24}$/, 'Choose a valid entry');
const requestId = z.uuid('Missing request ID');
const amount = z
  .number('Enter a quantity')
  .int('Use at most 3 decimal places')
  .min(0, 'Quantity cannot be below zero')
  .max(100_000_000, 'Quantity is too large');
const someAmount = amount.min(1, 'Enter a quantity above zero');
const price = z
  .number()
  .int('Enter a valid price')
  .min(0, 'Price cannot be below zero')
  .max(1_000_000_000, 'Price is too large');

const fields = {
  name: z.string().trim().min(1, 'Enter a name').max(40, 'Name is too long'),
  category: z.enum(CATEGORIES, 'Choose a category'),
  quantity: amount,
  unit: z.enum(UNITS, 'Choose a unit'),
  minimum: amount.default(0),
  pricePaise: price.default(0),
  brand: z.string().trim().max(30, 'Brand is too long').default(''),
  notes: z.string().trim().max(200, 'Notes are too long').default(''),
};

export const createItemSchema = z.object({
  ...fields,
  requestId,
  /** Also put it on the shopping list, this many. 0 means do not. */
  listQuantity: amount.default(0),
});
export const updateItemSchema = z.object(fields);
export const adjustSchema = z.object({
  change: z.number().int().min(-100_000_000).max(100_000_000),
});
export const listSchema = z.object({ quantity: someAmount });
export const purchaseSchema = z.object({
  requestId,
  listId: id,
  quantity: someAmount,
  pricePaise: price.default(0),
  boughtBy: id,
  date: z.string().refine(isRealDate, 'Choose a valid date'),
});

export type CreateItem = z.infer<typeof createItemSchema>;
export type UpdateItem = z.infer<typeof updateItemSchema>;
export type PurchaseInput = z.infer<typeof purchaseSchema>;
