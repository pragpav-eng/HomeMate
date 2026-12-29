import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { jwtVerify, SignJWT } from 'jose';
import type { Types } from 'mongoose';
import { AppError } from '../../lib/errors.js';
import { Session } from './model.js';

const ACCESS_TTL = '15m';
const JOIN_TTL = '7d';
const REFRESH_TTL_MS = 30 * 24 * 60 * 60 * 1000;
/** A phone on a weak network may miss the reply and send the old token again. */
const RETRY_GRACE_MS = 30_000;

export interface TokenPair {
  accessToken: string;
  refreshToken: string;
}

const sha256 = (value: string) => createHash('sha256').update(value).digest('hex');
const expired = () => new AppError(401, 'SESSION_EXPIRED', 'Please log in again');

export function createTokens(secret: string) {
  const key = new TextEncoder().encode(secret);
  // A different key, so a waiting request can never be used as a sign-in.
  const joinKey = new TextEncoder().encode(`${secret}:join-request`);

  async function issue(memberId: string, familyId: string = randomUUID()): Promise<TokenPair> {
    const refreshToken = randomBytes(32).toString('base64url');
    await Session.create({
      memberId,
      familyId,
      tokenHash: sha256(refreshToken),
      expiresAt: new Date(Date.now() + REFRESH_TTL_MS),
    });
    const accessToken = await new SignJWT({})
      .setProtectedHeader({ alg: 'HS256' })
      .setSubject(memberId)
      .setIssuedAt()
      .setExpirationTime(ACCESS_TTL)
      .sign(key);
    return { accessToken, refreshToken };
  }

  async function revokeFamily(familyId: string): Promise<void> {
    await Session.updateMany({ familyId, revokedAt: null }, { revokedAt: new Date() });
  }

  return {
    issue,

    issueJoinRequest(requestId: string): Promise<string> {
      return new SignJWT({})
        .setProtectedHeader({ alg: 'HS256' })
        .setSubject(requestId)
        .setIssuedAt()
        .setExpirationTime(JOIN_TTL)
        .sign(joinKey);
    },

    async verifyJoinRequest(token: string): Promise<string> {
      try {
        const { payload } = await jwtVerify(token, joinKey, { algorithms: ['HS256'] });
        if (payload.sub) return payload.sub;
      } catch {
        // fall through to the same error for every bad token
      }
      throw expired();
    },

    /** Whether any of these people is signed in on some phone. */
    async anySignedIn(memberIds: Types.ObjectId[]): Promise<boolean> {
      const live = await Session.exists({
        memberId: { $in: memberIds },
        expiresAt: { $gt: new Date() },
        // A token being refreshed is briefly revoked before its successor exists.
        $or: [{ revokedAt: null }, { rotatedAt: { $gt: new Date(Date.now() - RETRY_GRACE_MS) } }],
      });
      return live !== null;
    },

    /** Whose sign-in this is, while it is still usable. */
    async memberOf(refreshToken: string): Promise<string | null> {
      const session = await Session.findOne({
        tokenHash: sha256(refreshToken),
        revokedAt: null,
      });
      return session ? String(session.memberId) : null;
    },

    async rotate(refreshToken: string): Promise<TokenPair> {
      const tokenHash = sha256(refreshToken);
      const now = new Date();
      // Atomic, so two requests cannot both use the same live token.
      const live = await Session.findOneAndUpdate(
        { tokenHash, revokedAt: null, expiresAt: { $gt: now } },
        { revokedAt: now, rotatedAt: now },
      );
      if (live) return issue(String(live.memberId), live.familyId);

      const used = await Session.findOne({ tokenHash });
      if (!used) throw expired();
      const justRotated =
        used.rotatedAt !== null &&
        used.rotatedAt !== undefined &&
        now.getTime() - used.rotatedAt.getTime() < RETRY_GRACE_MS;
      const familyAlive = await Session.exists({ familyId: used.familyId, revokedAt: null });
      // Either way the old successors die. Outside the grace period a reused
      // token may have been stolen, so the whole login ends.
      await revokeFamily(used.familyId);
      if (justRotated && familyAlive) return issue(String(used.memberId), used.familyId);
      throw expired();
    },

    async revoke(refreshToken: string): Promise<void> {
      const session = await Session.findOne({ tokenHash: sha256(refreshToken) });
      if (!session) return;
      await revokeFamily(session.familyId);
      // Signed out on purpose, so no longer "just refreshed".
      await Session.updateMany({ familyId: session.familyId }, { rotatedAt: null });
    },

    async revokeAll(memberIds: string[]): Promise<void> {
      await Session.updateMany(
        { memberId: { $in: memberIds }, revokedAt: null },
        { revokedAt: new Date() },
      );
      await Session.updateMany({ memberId: { $in: memberIds } }, { rotatedAt: null });
    },

    async verifyAccess(token: string): Promise<string> {
      try {
        const { payload } = await jwtVerify(token, key, { algorithms: ['HS256'] });
        if (payload.sub) return payload.sub;
      } catch {
        // fall through to the same error for every bad token
      }
      throw expired();
    },
  };
}

export type Tokens = ReturnType<typeof createTokens>;
