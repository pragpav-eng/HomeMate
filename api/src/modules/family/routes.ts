import rateLimit from '@fastify/rate-limit';
import type { FastifyInstance } from 'fastify';
import { parse } from '../../lib/validate.js';
import { currentMember } from '../auth/member.js';
import type { Tokens } from '../auth/tokens.js';
import {
  createFamilySchema,
  joinFamilySchema,
  joinStatusSchema,
  refreshSchema,
  resetPinSchema,
} from './schema.js';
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

  app.post('/families/join', async (request, reply) => {
    const result = await families.join(parse(joinFamilySchema, request.body));
    return reply.status('pending' in result ? 202 : 200).send(result);
  });

  // Waiting phones ask often, so this has a higher limit.
  app.post(
    '/families/join/status',
    { config: { rateLimit: { max: 90, timeWindow: '1 minute' } } },
    async (request) => families.joinStatus(parse(joinStatusSchema, request.body).requestToken),
  );

  app.post('/families/reset-pin', async (request) =>
    families.resetPin(parse(resetPinSchema, request.body)),
  );

  app.post('/auth/refresh', async (request) =>
    tokens.rotate(parse(refreshSchema, request.body).refreshToken),
  );

  app.post('/auth/logout', async (request, reply) => {
    await families.logOut(parse(refreshSchema, request.body).refreshToken);
    return reply.status(204).send();
  });

  app.get('/family', async (request) => {
    return families.overview(await currentMember(request, tokens));
  });
}
