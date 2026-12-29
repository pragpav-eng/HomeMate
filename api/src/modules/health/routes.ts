import type { FastifyInstance } from 'fastify';
import mongoose from 'mongoose';

export function healthRoutes(app: FastifyInstance): void {
  app.get('/health', async (_request, reply) => {
    const databaseUp = mongoose.connection.readyState === mongoose.ConnectionStates.connected;
    return reply
      .status(databaseUp ? 200 : 503)
      .send({ status: databaseUp ? 'ok' : 'unavailable' });
  });
}
