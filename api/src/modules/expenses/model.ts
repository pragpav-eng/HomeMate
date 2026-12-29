import mongoose, { Schema } from 'mongoose';

const id = { type: Schema.Types.ObjectId, required: true } as const;
const member = { ...id, ref: 'Membership' } as const;

const shareSchema = new Schema(
  { membershipId: member, amountPaise: { type: Number, required: true } },
  { _id: false },
);

const expenseSchema = new Schema(
  {
    homeId: { ...id, ref: 'Home' },
    category: { type: String, required: true },
    note: { type: String, default: '' },
    amountPaise: { type: Number, required: true },
    paidBy: member,
    date: { type: String, required: true },
    splitType: { type: String, enum: ['equal'], default: 'equal' },
    shares: { type: [shareSchema], required: true },
    billId: { type: Schema.Types.ObjectId, ref: 'Bill', default: null },
    recordedBy: member,
    deletedAt: { type: Date, default: null },
  },
  { timestamps: true },
);
expenseSchema.index({ homeId: 1, date: -1 });
expenseSchema.index({ homeId: 1, billId: 1 });

const settlementSchema = new Schema(
  {
    homeId: { ...id, ref: 'Home' },
    fromMember: member,
    toMember: member,
    amountPaise: { type: Number, required: true },
    date: { type: String, required: true },
    recordedBy: member,
    status: { type: String, enum: ['active', 'rejected'], default: 'active' },
    rejectedBy: { type: Schema.Types.ObjectId, ref: 'Membership', default: null },
    rejectedAt: { type: Date, default: null },
  },
  { timestamps: true },
);
settlementSchema.index({ homeId: 1, createdAt: -1 });

export const Expense = mongoose.model('Expense', expenseSchema);
export const Settlement = mongoose.model('Settlement', settlementSchema);
