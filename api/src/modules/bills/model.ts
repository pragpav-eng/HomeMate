import mongoose, { Schema } from 'mongoose';
import { FREQUENCIES } from './recurrence.js';

export const BILL_TYPES = [
  'rent',
  'electricity',
  'water',
  'wifi',
  'gas',
  'maintenance',
  'other',
] as const;
export const PAYMENT_METHODS = ['upi', 'cash', 'bank'] as const;
export type BillType = (typeof BILL_TYPES)[number];

const home = {
  type: Schema.Types.ObjectId,
  ref: 'Home',
  required: true,
} as const;
const member = {
  type: Schema.Types.ObjectId,
  ref: 'Membership',
  required: true,
} as const;

const billSchema = new Schema(
  {
    homeId: home,
    type: { type: String, enum: BILL_TYPES, required: true },
    name: { type: String, required: true },
    amountPaise: { type: Number, required: true },
    dueDate: { type: String, required: true },
    assignedTo: {
      type: Schema.Types.ObjectId,
      ref: 'Membership',
      default: null,
    },
    status: { type: String, enum: ['unpaid', 'paid'], default: 'unpaid' },
    paidOn: { type: String, default: null },
    frequency: { type: String, enum: FREQUENCIES, default: 'once' },
    /** Only for a custom repeat. */
    everyDays: { type: Number, default: 0 },
    notes: { type: String, default: '' },
    /** A UPI ID or https link the family uses to pay this bill. */
    payTo: { type: String, default: '' },
    /** Shared by every month of a repeating bill. */
    seriesId: { type: Schema.Types.ObjectId, required: true },
    /** The series slot (month or date). Fixed, so no slot repeats. */
    period: { type: String, required: true },
    /** The day the bill is meant to fall on, even after a short month. */
    dueDay: { type: Number, required: true },
    createdBy: member,
    requestId: { type: String, required: true },
    deletedAt: { type: Date, default: null },
  },
  { timestamps: true },
);
billSchema.index({ homeId: 1, seriesId: 1, period: 1 }, { unique: true });
billSchema.index({ homeId: 1, requestId: 1 }, { unique: true });
billSchema.index({ homeId: 1, status: 1, dueDate: 1 });

const paymentSchema = new Schema(
  {
    homeId: home,
    billId: { type: Schema.Types.ObjectId, ref: 'Bill', required: true },
    seriesId: { type: Schema.Types.ObjectId, required: true },
    amountPaise: { type: Number, required: true },
    paidOn: { type: String, required: true },
    paidBy: member,
    recordedBy: member,
    method: { type: String, enum: PAYMENT_METHODS, default: 'cash' },
    hasReceipt: { type: Boolean, default: false },
    requestId: { type: String, required: true },
    voidedAt: { type: Date, default: null },
  },
  { timestamps: true },
);
paymentSchema.index({ homeId: 1, seriesId: 1, createdAt: -1 });
paymentSchema.index({ homeId: 1, requestId: 1 }, { unique: true });

const receiptSchema = new Schema(
  {
    homeId: home,
    paymentId: {
      type: Schema.Types.ObjectId,
      ref: 'BillPayment',
      required: true,
    },
    image: { type: Buffer, required: true },
  },
  { timestamps: true },
);
receiptSchema.index({ homeId: 1, paymentId: 1 }, { unique: true });

export const Receipt = mongoose.model('Receipt', receiptSchema);
export const Bill = mongoose.model('Bill', billSchema);
export const BillPayment = mongoose.model('BillPayment', paymentSchema);
