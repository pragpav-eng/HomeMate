import type { Types } from 'mongoose';
import { Membership } from './model.js';

/** Names of everyone who was ever in the family, so old records stay readable. */
export async function people(homeId: Types.ObjectId) {
  const members = await Membership.find({ homeId });
  const byId = new Map(
    members.map((m) => [
      String(m._id),
      {
        id: String(m._id),
        name: m.name ?? '',
        relation: m.relation,
        left: m.status !== 'active',
      },
    ]),
  );
  return (id: unknown) => (id ? (byId.get(String(id)) ?? null) : null);
}

export type People = Awaited<ReturnType<typeof people>>;
