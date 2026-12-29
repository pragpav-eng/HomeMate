import mongoose, { isValidObjectId, type ClientSession } from 'mongoose';
import { AppError } from '../../lib/errors.js';
import { recordActivity } from '../activity/model.js';
import type { CurrentMember } from '../auth/member.js';
import { Bill } from '../bills/model.js';
import type { Tokens } from '../auth/tokens.js';
import { Home, Membership, SignInRequest } from '../family/model.js';

const notFound = () => new AppError(404, 'NOT_FOUND', 'That person is not in your family');
const adminOnly = () => new AppError(403, 'ADMIN_ONLY', 'Only an admin can do this');

/**
 * Runs one change to a family's members at a time, so two admins acting at
 * once can never leave a family without an admin.
 */
async function changeMembers<T>(
  actor: CurrentMember,
  change: (session: ClientSession) => Promise<T>,
): Promise<T> {
  return mongoose.connection.transaction(async (session) => {
    // Writing the home makes concurrent transactions conflict and retry.
    await Home.updateOne({ _id: actor.homeId }, { $inc: { memberVersion: 1 } }, { session });
    const stillAdmin = await Membership.exists({
      _id: actor.id,
      homeId: actor.homeId,
      status: 'active',
      role: 'admin',
    }).session(session);
    if (!stillAdmin) throw adminOnly();

    const result = await change(session);

    const admins = await Membership.countDocuments({
      homeId: actor.homeId,
      status: 'active',
      role: 'admin',
    }).session(session);
    if (admins === 0) {
      throw new AppError(409, 'LAST_ADMIN', 'Make someone else admin first');
    }
    return result;
  });
}

async function findMember(actor: CurrentMember, id: string, session: ClientSession) {
  if (!isValidObjectId(id)) throw notFound();
  const member = await Membership.findOne({
    _id: id,
    homeId: actor.homeId,
    status: 'active',
  }).session(session);
  if (!member) throw notFound();
  return member;
}

export function createMemberService(tokens: Tokens) {
  return {
    /** Lets a waiting phone in, or turns it away. */
    async answerRequest(actor: CurrentMember, id: string, accept: boolean) {
      await changeMembers(actor, async (session) => {
        if (!isValidObjectId(id)) throw notFound();
        const request = await SignInRequest.findOne({
          _id: id,
          homeId: actor.homeId,
          status: 'pending',
        }).session(session);
        if (!request) throw notFound();
        const member = await Membership.findOne({
          _id: request.memberId,
          homeId: actor.homeId,
          status: { $in: ['pending', 'active'] },
        }).session(session);
        if (!member) throw notFound();
        request.status = accept ? 'approved' : 'declined';
        await request.save({ session });
        // Someone already in the family stays in it, whatever the answer.
        if (member.status === 'active') return;
        member.status = accept ? 'active' : 'declined';
        await member.save({ session });
        if (!accept) return;
        await recordActivity(
          {
            homeId: actor.homeId,
            actorId: member._id,
            action: 'member.joined',
            entityType: 'member',
            entityId: member._id,
          },
          session,
        );
      });
    },

    async setRole(actor: CurrentMember, id: string, role: 'admin' | 'member') {
      await changeMembers(actor, async (session) => {
        const member = await findMember(actor, id, session);
        if (member.role === role) return;
        member.role = role;
        await member.save({ session });
        await recordActivity(
          {
            homeId: actor.homeId,
            actorId: actor.id,
            action: role === 'admin' ? 'member.made_admin' : 'member.made_member',
            entityType: 'member',
            entityId: member._id,
          },
          session,
        );
      });
    },

    async remove(actor: CurrentMember, id: string) {
      if (id === String(actor.id)) {
        throw new AppError(409, 'CANNOT_REMOVE_SELF', 'You cannot remove yourself');
      }
      await changeMembers(actor, async (session) => {
        const member = await findMember(actor, id, session);
        member.status = 'removed';
        await member.save({ session });
        await SignInRequest.deleteMany({ memberId: member._id }, { session });
        await Bill.updateMany(
          { homeId: actor.homeId, assignedTo: member._id, status: 'unpaid' },
          { assignedTo: null },
          { session },
        );
        await recordActivity(
          {
            homeId: actor.homeId,
            actorId: actor.id,
            action: 'member.removed',
            entityType: 'member',
            entityId: member._id,
          },
          session,
        );
      });
      await tokens.revokeAll([id]);
    },
  };
}
