import mongoose, { Schema } from 'mongoose';

export const RELATIONS = [
  'dad',
  'mamma',
  'son',
  'daughter',
  'grandpa',
  'grandma',
  'other',
] as const;
export type Relation = (typeof RELATIONS)[number];

/** A home: one family and its shared PIN. */
const homeSchema = new Schema(
  {
    name: { type: String, required: true },
    /** Lower-case, single-spaced name. Unique, because people log in with it. */
    nameKey: { type: String, required: true, unique: true },
    pinHash: { type: String, required: true },
    recoveryCodeHash: { type: String, required: true },
    failedAttempts: { type: Number, default: 0 },
    lockedUntil: { type: Date, default: null },
    recoveryFailedAttempts: { type: Number, default: 0 },
    recoveryLockedUntil: { type: Date, default: null },
    /** Bumped on member changes, to run them one at a time. */
    memberVersion: { type: Number, default: 0 },
  },
  { timestamps: true },
);

const membershipSchema = new Schema(
  {
    homeId: { type: Schema.Types.ObjectId, ref: 'Home', required: true },
    relation: { type: String, enum: RELATIONS, required: true },
    name: { type: String, default: '' },
    nameKey: { type: String, default: '' },
    role: { type: String, enum: ['admin', 'member'], required: true },
    /** `pending` waits for an admin; `declined` may ask again. */
    status: {
      type: String,
      enum: ['active', 'left', 'removed', 'pending', 'declined'],
      default: 'active',
    },
  },
  { timestamps: true },
);
membershipSchema.index({ homeId: 1, relation: 1, nameKey: 1 }, { unique: true });

/**
 * One phone waiting for an admin to let it in: a new person, or a member signing
 * in again. The admin compares `code` with the one that phone shows.
 */
const signInRequestSchema = new Schema(
  {
    homeId: { type: Schema.Types.ObjectId, ref: 'Home', required: true, index: true },
    memberId: { type: Schema.Types.ObjectId, ref: 'Membership', required: true },
    code: { type: String, required: true },
    /** `used` once the accepted phone has signed in. */
    status: { type: String, enum: ['pending', 'approved', 'declined', 'used'], default: 'pending' },
    expiresAt: { type: Date, required: true, expires: 0 },
    usedAt: { type: Date, default: null },
  },
  { timestamps: true },
);

export const SignInRequest = mongoose.model('SignInRequest', signInRequestSchema);
export const Home = mongoose.model('Home', homeSchema);
export const Membership = mongoose.model('Membership', membershipSchema);
