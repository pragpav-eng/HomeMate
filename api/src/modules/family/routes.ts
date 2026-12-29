import rateLimit from '@fastify/rate-limit';
import type { FastifyInstance } from 'fastify';
import { parse } from '../../lib/validate.js';
import { currentMember } from '../auth/member.js';
import type { Tokens } from '../auth/tokens.js';
import { createFamilySchema, joinFamilySchema, refreshSchema, resetPinSchema } from './schema.js';
import { createFamilyService } from './service.js';

export async function familyRoutes(app: FastifyInstance, options: { tokens: Tokens }) {
  const { tokens } = options;
  const families = createFamilyService(tokens);

  // Per IP address, on top of the per-family lock.
  await app.register(rateLimit, { max: 30, timeWindow: '1 minute' });

  app.post('/families', async (request, reply) => {
    const result = await families.create(parse(createFamilySchema, request.body));
    return reply.status(201).send(result);
  });

  app.post('/families/join', async (request) =>
    families.join(parse(joinFamilySchema, request.body)),
  );

  app.post('/families/reset-pin', async (request) =>
    families.resetPin(parse(resetPinSchema, request.body)),
  );

  app.post('/auth/refresh', async (request) =>
    tokens.rotate(parse(refreshSchema, request.body).refreshToken),
  );

  app.post('/auth/logout', async (request, reply) => {
    await tokens.revoke(parse(refreshSchema, request.body).refreshToken);
    return reply.status(204).send();
  });

  app.get('/family', async (request) => {
    return families.overview(await currentMember(request, tokens));
  });
}
