import mongoose, { Schema } from 'mongoose';

export const BILL_TYPES = [
  'rent',
  'electricity',
  'water',
  'wifi',
  'gas',
  'maintenance',
] as const;
export type BillType = (typeof BILL_TYPES)[number];

const home = { type: Schema.Types.ObjectId, ref: 'Home', required: true } as const;
const member = { type: Schema.Types.ObjectId, ref: 'Membership', required: true } as const;

const billSchema = new Schema(
  {
    homeId: home,
    type: { type: String, enum: BILL_TYPES, required: true },
    name: { type: String, required: true },
    amountPaise: { type: Number, required: true },
    dueDate: { type: String, required: true },
    assignedTo: { type: Schema.Types.ObjectId, ref: 'Membership', default: null },
    status: { type: String, enum: ['unpaid', 'paid'], default: 'unpaid' },
    paidOn: { type: String, default: null },
    repeatsMonthly: { type: Boolean, default: false },
    /** Shared by every month of a repeating bill. */
    seriesId: { type: Schema.Types.ObjectId, required: true },
    /** The series' month slot, `YYYY-MM`. Never changes, so no month repeats. */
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
    requestId: { type: String, required: true },
    voidedAt: { type: Date, default: null },
  },
  { timestamps: true },
);
paymentSchema.index({ homeId: 1, seriesId: 1, createdAt: -1 });
paymentSchema.index({ homeId: 1, requestId: 1 }, { unique: true });

export const Bill = mongoose.model('Bill', billSchema);
export const BillPayment = mongoose.model('BillPayment', paymentSchema);
