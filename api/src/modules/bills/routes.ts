import type { FastifyInstance } from 'fastify';
import { parse } from '../../lib/validate.js';
import { currentMember } from '../auth/member.js';
import type { Tokens } from '../auth/tokens.js';
import { createBillSchema, payBillSchema, undoSchema, updateBillSchema } from './schema.js';
import { createBillService } from './service.js';

type ById = { Params: { id: string } };

export function billRoutes(app: FastifyInstance, options: { tokens: Tokens }) {
  const { tokens } = options;
  const bills = createBillService();

  app.get('/bills', async (request) => bills.list(await currentMember(request, tokens)));

  app.get<ById>('/bills/:id', async (request) =>
    bills.detail(await currentMember(request, tokens), request.params.id),
  );

  app.post('/bills', async (request, reply) => {
    const me = await currentMember(request, tokens);
    return reply.status(201).send(await bills.create(me, parse(createBillSchema, request.body)));
  });

  app.put<ById>('/bills/:id', async (request) => {
    const me = await currentMember(request, tokens);
    return bills.update(me, request.params.id, parse(updateBillSchema, request.body));
  });

  app.delete<ById>('/bills/:id', async (request, reply) => {
    await bills.remove(await currentMember(request, tokens), request.params.id);
    return reply.status(204).send();
  });

  app.get<ById>('/receipts/:id', async (request) =>
    bills.receipt(await currentMember(request, tokens), request.params.id),
  );

  // Room for a receipt photo.
  app.post<ById>('/bills/:id/pay', { bodyLimit: 2_000_000 }, async (request, reply) => {
    const me = await currentMember(request, tokens);
    await bills.pay(me, request.params.id, parse(payBillSchema, request.body));
    return reply.status(204).send();
  });

  app.post<ById>('/bills/:id/undo-payment', async (request, reply) => {
    const me = await currentMember(request, tokens);
    const { confirm } = parse(undoSchema, request.body);
    await bills.undoPayment(me, request.params.id, confirm);
    return reply.status(204).send();
  });
}
