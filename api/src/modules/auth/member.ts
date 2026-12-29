import type { FastifyRequest } from 'fastify';
import type { Types } from 'mongoose';
import { AppError } from '../../lib/errors.js';
import { Membership } from '../family/model.js';
import type { Tokens } from './tokens.js';

/** The signed-in person. Every query for family data is scoped by `homeId`. */
export interface CurrentMember {
  id: Types.ObjectId;
  homeId: Types.ObjectId;
  role: 'admin' | 'member';
}

/**
 * Reads the person from the access token and the database. Nothing about who
 * they are, or which home they belong to, is taken from the request.
 */
export async function currentMember(
  request: FastifyRequest,
  tokens: Tokens,
): Promise<CurrentMember> {
  const token = request.headers.authorization?.replace(/^Bearer /, '') ?? '';
  const id = await tokens.verifyAccess(token);
  const member = await Membership.findOne({ _id: id, status: 'active' });
  if (!member) throw new AppError(401, 'SESSION_EXPIRED', 'Please log in again');
  return { id: member._id, homeId: member.homeId, role: member.role };
}
