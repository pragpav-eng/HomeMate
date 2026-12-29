import type { FastifyInstance } from 'fastify';
import { parse } from '../../lib/validate.js';
import { currentMember } from '../auth/member.js';
import type { Tokens } from '../auth/tokens.js';
import {
  adjustSchema,
  createItemSchema,
  listSchema,
  purchaseSchema,
  updateItemSchema,
} from './schema.js';
import { createGroceryService } from './service.js';

type ById = { Params: { id: string } };

export function groceryRoutes(app: FastifyInstance, options: { tokens: Tokens }) {
  const { tokens } = options;
  const groceries = createGroceryService();

  app.get('/groceries', async (request) => groceries.list(await currentMember(request, tokens)));

  app.post('/groceries', async (request, reply) => {
    const me = await currentMember(request, tokens);
    const item = await groceries.create(me, parse(createItemSchema, request.body));
    return reply.status(201).send(item);
  });

  app.put<ById>('/groceries/:id', async (request) => {
    const me = await currentMember(request, tokens);
    return groceries.update(me, request.params.id, parse(updateItemSchema, request.body));
  });

  app.delete<ById>('/groceries/:id', async (request, reply) => {
    await groceries.remove(await currentMember(request, tokens), request.params.id);
    return reply.status(204).send();
  });

  app.post<ById>('/groceries/:id/adjust', async (request) => {
    const me = await currentMember(request, tokens);
    const { change } = parse(adjustSchema, request.body);
    return groceries.adjust(me, request.params.id, change);
  });

  app.put<ById>('/groceries/:id/list', async (request) => {
    const me = await currentMember(request, tokens);
    const { quantity } = parse(listSchema, request.body);
    return groceries.addToList(me, request.params.id, quantity);
  });

  app.delete<ById>('/groceries/:id/list', async (request, reply) => {
    await groceries.removeFromList(await currentMember(request, tokens), request.params.id);
    return reply.status(204).send();
  });

  app.post('/shopping-list/add-low', async (request) =>
    groceries.addLowToList(await currentMember(request, tokens)),
  );

  app.post<ById>('/groceries/:id/purchase', async (request, reply) => {
    const me = await currentMember(request, tokens);
    await groceries.purchase(me, request.params.id, parse(purchaseSchema, request.body));
    return reply.status(204).send();
  });

  app.get<{ Querystring: { itemId?: string } }>('/purchases', async (request) =>
    groceries.history(await currentMember(request, tokens), request.query.itemId),
  );
}
