import { randomInt } from 'node:crypto';
import { hash, verify } from '@node-rs/argon2';
import mongoose, { type ClientSession, type Types } from 'mongoose';
import { normaliseCode, randomCode } from '../../lib/codes.js';
import { AppError } from '../../lib/errors.js';
import { recordActivity } from '../activity/model.js';
import type { CurrentMember } from '../auth/member.js';
import type { Tokens } from '../auth/tokens.js';
import { takeAttempt } from './attempts.js';
import { Home, Membership, SignInRequest, type Relation } from './model.js';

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
const REQUEST_LIFE_MS = 7 * 24 * 60 * 60 * 1000;

/** A phone whose reply was lost may ask for its accepted sign-in again. */
const CLAIM_GRACE_MS = 2 * 60 * 1000;

/** Refuses when the admin's list is full. A person's own request does not count. */
async function checkRoom(
  homeId: Types.ObjectId,
  memberId?: Types.ObjectId,
  session?: ClientSession,
) {
  const waiting = await SignInRequest.countDocuments({
    homeId,
    status: 'pending',
    expiresAt: { $gt: new Date() },
    ...(memberId && { memberId: { $ne: memberId } }),
  }).session(session ?? null);
  if (waiting >= MAX_WAITING) {
    throw new AppError(409, 'TOO_MANY_REQUESTS', 'Ask your admin to clear the waiting requests');
  }
}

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
  // Before recording them, so a full list leaves nothing behind.
  if (status === 'pending') await checkRoom(homeId);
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

/** A newer request for the same person replaces the older one. */
async function askAdmin(homeId: Types.ObjectId, memberId: Types.ObjectId) {
  return mongoose.connection.transaction(async (session) => {
    // Writing the home runs these one at a time.
    await Home.updateOne({ _id: homeId }, { $inc: { memberVersion: 1 } }, { session });
    await checkRoom(homeId, memberId, session);
    await SignInRequest.deleteMany({ memberId }, { session });
    const [request] = await SignInRequest.create(
      [
        {
          homeId,
          memberId,
          code: String(randomInt(10_000)).padStart(4, '0'),
          expiresAt: new Date(Date.now() + REQUEST_LIFE_MS),
        },
      ],
      { session },
    );
    return request!;
  });
}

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

  /** With no admin signed in anywhere, nobody could accept a returning member. */
  async function adminCanAnswer(homeId: Types.ObjectId) {
    const admins = await Membership.find({ homeId, role: 'admin', status: 'active' }, { _id: 1 });
    return tokens.anySignedIn(admins.map((admin) => admin._id as Types.ObjectId));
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
      if (member.status === 'active' && !(await adminCanAnswer(home._id))) {
        return session(home, member);
      }
      const request = await askAdmin(home._id, member._id);
      return {
        pending: true as const,
        requestToken: await tokens.issueJoinRequest(request.id),
        code: request.code,
        family: { name: home.name },
      };
    },

    /** What a waiting person's phone asks. An accepted request signs in once. */
    async joinStatus(requestToken: string) {
      const id = await tokens.verifyJoinRequest(requestToken);
      const request = await SignInRequest.findById(id);
      // Gone means replaced by a newer request, or cancelled by a new PIN.
      if (!request || request.status === 'declined') return { status: 'declined' as const };
      const member = await Membership.findById(request.memberId);
      if (request.status === 'pending') {
        const waiting = member?.status === 'pending' || member?.status === 'active';
        return { status: waiting ? ('pending' as const) : ('declined' as const) };
      }
      const claimed = await SignInRequest.updateOne(
        { _id: request._id, status: 'approved' },
        { status: 'used', usedAt: new Date() },
      );
      const justUsed =
        request.usedAt != null && Date.now() - request.usedAt.getTime() < CLAIM_GRACE_MS;
      const home = await Home.findById(request.homeId);
      if ((claimed.modifiedCount !== 1 && !justUsed) || member?.status !== 'active' || !home) {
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
      await SignInRequest.deleteMany({ homeId: home._id });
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
      const asked =
        me.role === 'admin'
          ? await SignInRequest.find({ homeId: me.homeId, status: 'pending' }).sort({
              createdAt: 1,
            })
          : [];
      const askers = await Membership.find({
        _id: { $in: asked.map((r) => r.memberId) },
        homeId: me.homeId,
        status: { $in: ['pending', 'active'] },
      });
      const requests = asked.flatMap((request) => {
        const member = askers.find((m) => m._id.equals(request.memberId));
        if (!member) return [];
        return {
          id: String(request._id),
          relation: member.relation,
          name: member.name,
          code: request.code,
          newPhone: member.status === 'active',
        };
      });
      return {
        family: { name: home.name },
        requests,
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
