import { hash, verify } from '@node-rs/argon2';
import type { Types } from 'mongoose';
import { normaliseCode, randomCode } from '../../lib/codes.js';
import { AppError } from '../../lib/errors.js';
import { recordActivity } from '../activity/model.js';
import type { CurrentMember } from '../auth/member.js';
import type { Tokens } from '../auth/tokens.js';
import { takeAttempt } from './attempts.js';
import { Home, Membership, type Relation } from './model.js';

interface Who {
  familyName: string;
  relation: Relation;
  name: string;
}

const wrongLogin = () => new AppError(401, 'WRONG_LOGIN', 'Wrong family name or PIN');
const wrongRecovery = () =>
  new AppError(401, 'WRONG_RECOVERY', 'Wrong family name or recovery code');

const key = (text: string) => text.trim().replace(/\s+/g, ' ').toLowerCase();
const isDuplicate = (error: unknown) => (error as { code?: number }).code === 11000;

async function newRecoveryCode() {
  const code = randomCode(12);
  return { shown: code.match(/.{4}/g)!.join('-'), hash: await hash(code) };
}

/** More waiting requests than this and new ones are refused. */
const MAX_WAITING = 10;

const removed = () => new AppError(403, 'REMOVED', 'You are no longer a member of this family');

/** The active member these details belong to, if there is one. */
async function findActive(homeId: Types.ObjectId, who: Who) {
  const nameKey = key(who.name);
  const sameRelation = await Membership.find({ homeId, relation: who.relation, status: 'active' });

  const named = sameRelation.find((m) => m.nameKey === nameKey);
  if (named || nameKey !== '') return named;
  if (sameRelation.length > 1) {
    throw new AppError(409, 'NAME_NEEDED', 'Type your name, so we know which one you are');
  }
  return sameRelation[0];
}

/**
 * Finds this person in the family, or records them. A new person is `pending`
 * until an admin accepts, unless they hold the recovery code.
 */
async function findOrAddMember(homeId: Types.ObjectId, who: Who, status: 'active' | 'pending') {
  const found = await findActive(homeId, who);
  if (found) return found;

  const nameKey = key(who.name);
  if (status === 'pending') {
    const waiting = await Membership.countDocuments({ homeId, status: 'pending' });
    if (waiting >= MAX_WAITING) {
      throw new AppError(409, 'TOO_MANY_REQUESTS', 'Ask your admin to clear the waiting requests');
    }
  }
  const identity = { homeId, relation: who.relation, nameKey };
  try {
    const added = await Membership.create({ ...identity, name: who.name, role: 'member', status });
    if (status === 'active') await recordJoined(added);
    return added;
  } catch (error) {
    if (!isDuplicate(error)) throw error;
    // Asked before, added a moment ago, or was removed earlier.
    const existing = await Membership.findOne(identity);
    if (!existing || existing.status === 'removed' || existing.status === 'left') throw removed();
    if (existing.status !== 'active') {
      existing.status = status;
      await existing.save();
      if (status === 'active') await recordJoined(existing);
    }
    return existing;
  }
}

const recordJoined = (member: { _id: Types.ObjectId; homeId: Types.ObjectId }) =>
  recordActivity({
    homeId: member.homeId,
    actorId: member._id,
    action: 'member.joined',
    entityType: 'member',
    entityId: member._id,
  });

export function createFamilyService(tokens: Tokens) {
  // Checked for unknown families, so they take as long as known ones.
  const dummyHash = hash(randomCode(12));

  async function session(
    home: { name: string },
    member: { id?: string; relation: string; name?: string | null },
  ) {
    return {
      ...(await tokens.issue(member.id!)),
      family: { name: home.name },
      member: { relation: member.relation, name: member.name ?? '' },
    };
  }

  return {
    async create(input: Who & { pin: string }) {
      const recovery = await newRecoveryCode();
      let home;
      try {
        home = await Home.create({
          name: input.familyName,
          nameKey: key(input.familyName),
          pinHash: await hash(input.pin),
          recoveryCodeHash: recovery.hash,
        });
      } catch (error) {
        if (!isDuplicate(error)) throw error;
        throw new AppError(
          409,
          'FAMILY_TAKEN',
          'That family name is taken. Add something, like your city or flat number.',
        );
      }
      const member = await Membership.create({
        homeId: home._id,
        relation: input.relation,
        name: input.name,
        nameKey: key(input.name),
        role: 'admin',
      });
      await recordActivity({
        homeId: home._id,
        actorId: member._id,
        action: 'family.created',
        entityType: 'family',
        entityId: home._id,
      });
      return { ...(await session(home, member)), recoveryCode: recovery.shown };
    },

    async join(input: Who & { pin: string }) {
      const home = await Home.findOne({ nameKey: key(input.familyName) });
      if (!home) {
        await verify(await dummyHash, input.pin);
        throw wrongLogin();
      }
      const attempt = await takeAttempt(home._id, 'pin');
      if (!(await verify(home.pinHash, input.pin))) return attempt.failed(wrongLogin());
      await attempt.succeeded();
      const member = await findOrAddMember(home._id, input, 'pending');
      if (member.status === 'active') return session(home, member);
      return {
        pending: true as const,
        requestToken: await tokens.issueJoinRequest(member.id),
        family: { name: home.name },
      };
    },

    /** What a waiting person's phone asks. An accepted request signs in once. */
    async joinStatus(requestToken: string) {
      const id = await tokens.verifyJoinRequest(requestToken);
      const member = await Membership.findById(id);
      if (member?.status === 'pending') return { status: 'pending' as const };
      if (member?.status !== 'active') return { status: 'declined' as const };
      const claimed = await Membership.updateOne(
        { _id: member._id, awaitingSignIn: true },
        { awaitingSignIn: false },
      );
      const home = await Home.findById(member.homeId);
      if (claimed.modifiedCount !== 1 || !home) {
        throw new AppError(401, 'SESSION_EXPIRED', 'Please log in again');
      }
      return { status: 'accepted' as const, session: await session(home, member) };
    },

    /** A family with other people in it must keep an admin who is signed in. */
    async logOut(refreshToken: string) {
      const memberId = await tokens.memberOf(refreshToken);
      const me = memberId
        ? await Membership.findOne({ _id: memberId, status: 'active', role: 'admin' })
        : null;
      if (me) {
        const others = { homeId: me.homeId, status: 'active' as const, _id: { $ne: me._id } };
        const hasOthers = await Membership.exists(others);
        const hasAdmin = await Membership.exists({ ...others, role: 'admin' });
        if (hasOthers && !hasAdmin) {
          throw new AppError(409, 'LAST_ADMIN', 'Make someone else admin, then log out');
        }
      }
      await tokens.revoke(refreshToken);
    },

    async resetPin(input: Who & { recoveryCode: string; newPin: string }) {
      const code = normaliseCode(input.recoveryCode);
      const home = await Home.findOne({ nameKey: key(input.familyName) });
      if (!home) {
        await verify(await dummyHash, code);
        throw wrongRecovery();
      }
      const attempt = await takeAttempt(home._id, 'recovery');
      if (!(await verify(home.recoveryCodeHash, code))) return attempt.failed(wrongRecovery());
      await attempt.succeeded();
      const member = await findOrAddMember(home._id, input, 'active');

      const recovery = await newRecoveryCode();
      // Matching the old hash makes each recovery code usable once.
      const changed = await Home.updateOne(
        { _id: home._id, recoveryCodeHash: home.recoveryCodeHash },
        {
          pinHash: await hash(input.newPin),
          recoveryCodeHash: recovery.hash,
          failedAttempts: 0,
          lockedUntil: null,
        },
      );
      if (changed.modifiedCount !== 1) throw wrongRecovery();
      const members = await Membership.find({ homeId: home._id }, { _id: 1 });
      await tokens.revokeAll(members.map((m) => String(m._id)));
      return { ...(await session(home, member)), recoveryCode: recovery.shown };
    },

    /** The home comes from the signed-in membership, never from the request. */
    async overview(me: CurrentMember) {
      const home = await Home.findById(me.homeId);
      if (!home) throw new AppError(401, 'SESSION_EXPIRED', 'Please log in again');

      const members = await Membership.find({ homeId: me.homeId, status: 'active' }).sort({
        createdAt: 1,
        _id: 1,
      });
      // Only admins see who is waiting.
      const waiting =
        me.role === 'admin'
          ? await Membership.find({ homeId: me.homeId, status: 'pending' }).sort({ updatedAt: 1 })
          : [];
      return {
        family: { name: home.name },
        requests: waiting.map((m) => ({ id: String(m._id), relation: m.relation, name: m.name })),
        members: members.map((m) => ({
          id: String(m._id),
          relation: m.relation,
          name: m.name,
          admin: m.role === 'admin',
          you: m._id.equals(me.id),
        })),
      };
    },
  };
}
