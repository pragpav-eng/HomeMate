import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import { parse } from '../../lib/validate.js';
import { currentMember } from '../auth/member.js';
import type { Tokens } from '../auth/tokens.js';
import { createMemberService } from './service.js';

const roleSchema = z.object({ role: z.enum(['admin', 'member'], 'Choose a role') });

export function memberRoutes(app: FastifyInstance, options: { tokens: Tokens }) {
  const { tokens } = options;
  const members = createMemberService(tokens);

  for (const [verb, accept] of [
    ['approve', true],
    ['decline', false],
  ] as const) {
    app.post<{ Params: { id: string } }>(`/join-requests/:id/${verb}`, async (request, reply) => {
      const actor = await currentMember(request, tokens);
      await members.answerRequest(actor, request.params.id, accept);
      return reply.status(204).send();
    });
  }

  app.put<{ Params: { id: string } }>('/members/:id/role', async (request, reply) => {
    const actor = await currentMember(request, tokens);
    await members.setRole(actor, request.params.id, parse(roleSchema, request.body).role);
    return reply.status(204).send();
  });

  app.delete<{ Params: { id: string } }>('/members/:id', async (request, reply) => {
    const actor = await currentMember(request, tokens);
    await members.remove(actor, request.params.id);
    return reply.status(204).send();
  });
}
