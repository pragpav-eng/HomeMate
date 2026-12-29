import { randomUUID } from 'node:crypto';
import { MongoMemoryReplSet } from 'mongodb-memory-server';
import mongoose from 'mongoose';
import { afterAll, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { buildApp } from '../src/app.js';
import { Membership, SignInRequest } from '../src/modules/family/model.js';
import { todayInIndia } from '../src/lib/dates.js';
import { GroceryItem, Purchase } from '../src/modules/groceries/model.js';

let database: MongoMemoryReplSet;
let app: ReturnType<typeof buildApp>;

beforeAll(async () => {
  database = await MongoMemoryReplSet.create({ replSet: { count: 1 } });
  await mongoose.connect(database.getUri());
});

afterAll(async () => {
  await mongoose.disconnect();
  await database.stop();
});

beforeEach(async () => {
  await mongoose.connection.dropDatabase();
  await Promise.all(Object.values(mongoose.models).map((model) => model.syncIndexes()));
  app = buildApp({ jwtSecret: 'test-secret-that-is-at-least-32-characters' });
});

interface Person {
  accessToken: string;
  id: string;
}

type Method = 'GET' | 'POST' | 'PUT' | 'DELETE';

const call = (who: Person, method: Method, url: string, payload?: object) =>
  app.inject({
    method,
    url,
    payload,
    headers: { authorization: `Bearer ${who.accessToken}` },
  });

async function signIn(url: string, familyName: string, relation: string): Promise<Person> {
  const payload = { familyName, relation, pin: '482915' };
  let body = (await app.inject({ method: 'POST', url, payload })).json();
  if (body.pending) {
    // An admin accepts, then the waiting phone picks up its sign-in.
    await Membership.updateMany({ status: 'pending' }, { status: 'active' });
    await SignInRequest.updateMany({ status: 'pending' }, { status: 'approved' });
    const answer = await app.inject({
      method: 'POST',
      url: '/families/join/status',
      payload: { requestToken: body.requestToken },
    });
    body = answer.json().session;
  }
  const family = (await call(body, 'GET', '/family')).json();
  return {
    ...body,
    id: family.members.find((m: { you: boolean }) => m.you).id,
  };
}
const createFamily = (name: string) => signIn('/families', name, 'dad');
const joinFamily = (name: string, relation: string) => signIn('/families/join', name, relation);

const itemBody = (changes: object = {}) => ({
  name: 'Rice',
  category: 'grains',
  quantity: 5_000,
  unit: 'kg',
  minimum: 2_000,
  requestId: randomUUID(),
  ...changes,
});

const addItem = async (who: Person, changes: object = {}) =>
  (await call(who, 'POST', '/groceries', itemBody(changes))).json();

const buy = (who: Person, item: { id: string; listId: string }, changes: object = {}) =>
  call(who, 'POST', `/groceries/${item.id}/purchase`, {
    requestId: randomUUID(),
    listId: item.listId,
    quantity: 1_000,
    boughtBy: who.id,
    date: todayInIndia(),
    ...changes,
  });

const groceries = async (who: Person) => (await call(who, 'GET', '/groceries')).json();
const history = async (who: Person) => (await call(who, 'GET', '/purchases')).json().purchases;

describe('grocery stock', () => {
  it('marks items in stock, running low or out of stock', async () => {
    const dad = await createFamily('Sharma Family');
    const rice = await addItem(dad);
    const adjust = async (change: number) =>
      (await call(dad, 'POST', `/groceries/${rice.id}/adjust`, { change })).json();

    expect(rice.status).toBe('in');
    expect(await adjust(-3_000)).toMatchObject({ quantity: 2_000, status: 'low' });
    expect(await adjust(-9_000)).toMatchObject({ quantity: 0, status: 'out' });
    expect((await groceries(dad)).counts).toEqual({ total: 1, low: 0, out: 1, shopping: 0 });
  });

  it('does not list the same thing twice', async () => {
    const dad = await createFamily('Sharma Family');
    const requestId = randomUUID();
    const first = await addItem(dad, { requestId });
    expect((await addItem(dad, { requestId })).id).toBe(first.id);

    const same = await call(dad, 'POST', '/groceries', itemBody({ name: '  RICE ' }));
    expect(same.statusCode).toBe(409);
    expect((await call(dad, 'DELETE', `/groceries/${first.id}`)).statusCode).toBe(204);
    expect((await call(dad, 'POST', '/groceries', itemBody())).statusCode).toBe(201);
  });

  it('lets only the adder or an admin change or delete an item', async () => {
    const dad = await createFamily('Sharma Family');
    const son = await joinFamily('Sharma Family', 'son');
    const rice = await addItem(dad);

    expect((await call(son, 'PUT', `/groceries/${rice.id}`, itemBody())).statusCode).toBe(403);
    expect((await call(son, 'DELETE', `/groceries/${rice.id}`)).statusCode).toBe(403);
    // Anyone can use stock up.
    const used = await call(son, 'POST', `/groceries/${rice.id}/adjust`, { change: -1_000 });
    expect(used.statusCode).toBe(200);
  });
});

describe('shopping and buying', () => {
  it('adds the stock once, however often it is sent', async () => {
    const dad = await createFamily('Sharma Family');
    const son = await joinFamily('Sharma Family', 'son');
    const rice = await addItem(dad, { listQuantity: 1_000 });
    const requestId = randomUUID();

    expect((await buy(son, rice, { requestId, pricePaise: 6_500 })).statusCode).toBe(204);
    expect((await buy(son, rice, { requestId })).statusCode).toBe(204);
    expect((await buy(dad, rice)).statusCode).toBe(409);

    expect((await groceries(dad)).items[0]).toMatchObject({ quantity: 6_000, listId: null });
    expect(await history(dad)).toMatchObject([
      { name: 'Rice', quantity: 1_000, pricePaise: 6_500, boughtBy: { id: son.id } },
    ]);
  });

  it('adds the stock once when two people buy at the same moment', async () => {
    const dad = await createFamily('Sharma Family');
    const son = await joinFamily('Sharma Family', 'son');
    const rice = await addItem(dad, { listQuantity: 1_000 });

    const results = await Promise.all([buy(dad, rice), buy(son, rice)]);

    expect(results.map((r) => r.statusCode).sort()).toEqual([204, 409]);
    expect(await Purchase.countDocuments()).toBe(1);
    expect((await GroceryItem.findById(rice.id))!.quantity).toBe(6_000);
  });

  it('keeps one entry when listed again, and lists low items', async () => {
    const dad = await createFamily('Sharma Family');
    const rice = await addItem(dad, { listQuantity: 1_000 });
    await addItem(dad, { name: 'Milk', unit: 'litre', quantity: 0 });
    await addItem(dad, { name: 'Salt', quantity: 9_000 });

    const again = await call(dad, 'PUT', `/groceries/${rice.id}/list`, { quantity: 3_000 });
    expect(again.json()).toMatchObject({ listId: rice.listId, listQuantity: 3_000 });
    expect((await call(dad, 'POST', '/shopping-list/add-low')).json()).toEqual({ added: 1 });
    expect((await groceries(dad)).counts.shopping).toBe(2);

    await call(dad, 'DELETE', `/groceries/${rice.id}/list`);
    expect((await buy(dad, rice)).statusCode).toBe(409);
  });
});

describe('one family cannot touch another', () => {
  it('hides and protects items, the list and history', async () => {
    const dad = await createFamily('Sharma Family');
    const rao = await createFamily('Rao Family');
    const rice = await addItem(dad, { listQuantity: 1_000 });
    await buy(dad, rice);
    const url = `/groceries/${rice.id}`;

    expect((await groceries(rao)).items).toEqual([]);
    expect(await history(rao)).toEqual([]);
    const theirs = (await call(rao, 'GET', `/purchases?itemId=${rice.id}`)).json();
    expect(theirs.purchases).toEqual([]);
    for (const attempt of [
      call(rao, 'PUT', url, itemBody()),
      call(rao, 'DELETE', url),
      call(rao, 'POST', `${url}/adjust`, { change: -1 }),
      call(rao, 'PUT', `${url}/list`, { quantity: 1 }),
      call(rao, 'DELETE', `${url}/list`),
      buy(rao, rice),
    ]) {
      expect((await attempt).statusCode).toBe(404);
    }
    await call(rao, 'POST', '/shopping-list/add-low');

    const oats = await addItem(dad, { name: 'Oats', listQuantity: 1_000 });
    expect((await buy(dad, oats, { boughtBy: rao.id })).statusCode).toBe(400);
  });
});

describe('groceries on the dashboard', () => {
  it('counts real items and shows what was recently added or bought', async () => {
    const dad = await createFamily('Sharma Family');
    const rao = await createFamily('Rao Family');
    const home = async (who: Person) => (await call(who, 'GET', '/home')).json().groceries;
    const rice = await addItem(dad, { listQuantity: 1_000 });
    await addItem(dad, { name: 'Milk', quantity: 0 });
    await buy(dad, rice);

    const mine = await home(dad);
    expect(mine).toMatchObject({ total: 2, low: 0, out: 1, shopping: 0 });
    expect(mine.recent.map((r: { kind: string; name: string }) => `${r.kind} ${r.name}`)).toEqual([
      'bought Rice',
      'added Milk',
      'added Rice',
    ]);
    expect(await home(rao)).toEqual({ total: 0, low: 0, out: 0, shopping: 0, recent: [] });
  });
});
