import type { FastifyInstance } from 'fastify';
import { currentMember } from '../auth/member.js';
import type { Tokens } from '../auth/tokens.js';
import { homeSummary } from './service.js';

export function homeRoutes(app: FastifyInstance, options: { tokens: Tokens }) {
  app.get('/home', async (request) => homeSummary(await currentMember(request, options.tokens)));
}
