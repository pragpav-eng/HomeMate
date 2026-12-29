import type { FastifyError, FastifyInstance } from 'fastify';

/** Every error leaves the API as { error: { code, message } }. */
export function registerErrorHandlers(app: FastifyInstance): void {
  app.setNotFoundHandler((_request, reply) =>
    reply.status(404).send({ error: { code: 'NOT_FOUND', message: 'Not found' } }),
  );

  app.setErrorHandler((error: FastifyError, request, reply) => {
    const status = error.statusCode ?? 500;
    if (status >= 500) {
      request.log.error(error);
      return reply
        .status(500)
        .send({ error: { code: 'SERVER_ERROR', message: 'Something went wrong' } });
    }
    if (status === 429 && error.code !== 'LOCKED') {
      return reply
        .status(429)
        .send({ error: { code: 'RATE_LIMITED', message: 'Too many tries. Wait a minute.' } });
    }
    return reply
      .status(status)
      .send({ error: { code: error.code ?? 'BAD_REQUEST', message: error.message } });
  });
}
