import mongoose, { Schema, type ClientSession, type Types } from 'mongoose';

const activitySchema = new Schema(
  {
    homeId: { type: Schema.Types.ObjectId, ref: 'Home', required: true },
    actorId: { type: Schema.Types.ObjectId, ref: 'Membership', required: true },
    action: { type: String, required: true },
    entityType: { type: String, required: true },
    entityId: { type: Schema.Types.ObjectId, required: true },
    details: { type: Schema.Types.Mixed, default: {} },
  },
  { timestamps: true },
);
activitySchema.index({ homeId: 1, createdAt: -1 });

export const Activity = mongoose.model('Activity', activitySchema);

export interface ActivityEntry {
  homeId: Types.ObjectId;
  actorId: Types.ObjectId;
  action: string;
  entityType: string;
  entityId: Types.ObjectId;
  details?: Record<string, unknown>;
}

export async function recordActivity(entry: ActivityEntry, session?: ClientSession) {
  await Activity.create([entry], { session });
}
