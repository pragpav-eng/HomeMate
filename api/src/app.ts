import Fastify, { type FastifyInstance } from 'fastify';
import { createTokens } from './modules/auth/tokens.js';
import { familyRoutes } from './modules/family/routes.js';
import { billRoutes } from './modules/bills/routes.js';
import { memberRoutes } from './modules/members/routes.js';
import { groceryRoutes } from './modules/groceries/routes.js';
import { homeRoutes } from './modules/home/routes.js';
import { healthRoutes } from './modules/health/routes.js';
import { registerErrorHandlers } from './plugins/errors.js';

export function buildApp(options: { jwtSecret: string; logger?: boolean }): FastifyInstance {
  const app = Fastify({ logger: options.logger ?? false });
  registerErrorHandlers(app);
  const tokens = createTokens(options.jwtSecret);
  app.register(healthRoutes);
  app.register(familyRoutes, { tokens });
  app.register(memberRoutes, { tokens });
  app.register(billRoutes, { tokens });
  app.register(groceryRoutes, { tokens });
  app.register(homeRoutes, { tokens });
  return app;
}
