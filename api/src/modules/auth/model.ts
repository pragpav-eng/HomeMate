import mongoose, { Schema } from 'mongoose';

const sessionSchema = new Schema(
  {
    memberId: { type: Schema.Types.ObjectId, ref: 'Membership', required: true, index: true },
    tokenHash: { type: String, required: true, unique: true },
    familyId: { type: String, required: true, index: true },
    expiresAt: { type: Date, required: true, expires: 0 },
    revokedAt: { type: Date, default: null },
    /** Set only when the token was swapped for a new one, not on logout. */
    rotatedAt: { type: Date, default: null },
  },
  { timestamps: true },
);

export const Session = mongoose.model('Session', sessionSchema);
