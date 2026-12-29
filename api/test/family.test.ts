import { MongoMemoryReplSet } from 'mongodb-memory-server';
import mongoose from 'mongoose';
import { afterAll, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { buildApp } from '../src/app.js';
import { Session } from '../src/modules/auth/model.js';
import { Home, Membership } from '../src/modules/family/model.js';

let database: MongoMemoryReplSet;
let app: ReturnType<typeof buildApp>;

beforeAll(async () => {
  database = await MongoMemoryReplSet.create({ replSet: { count: 1 } });
  await mongoose.connect(database.getUri());
  await Promise.all([Home.init(), Membership.init()]);
});

afterAll(async () => {
  await mongoose.disconnect();
  await database.stop();
});

beforeEach(async () => {
  await Promise.all([Home.deleteMany({}), Membership.deleteMany({}), Session.deleteMany({})]);
  // A new app for each test resets the per-IP limit.
  app = buildApp({ jwtSecret: 'test-secret-that-is-at-least-32-characters' });
});

const sharma = { familyName: 'Sharma Family', relation: 'dad', name: 'Ravi', pin: '482915' };
const post = (url: string, payload: object) => app.inject({ method: 'POST', url, payload });
const create = async (body: object = sharma) => (await post('/families', body)).json();
const join = (changes: object = {}) => post('/families/join', { ...sharma, ...changes });
const family = (token: string) =>
  app.inject({ url: '/family', headers: { authorization: `Bearer ${token}` } });
const people = async (token: string) =>
  (await family(token)).json().members.map((m: { name: string }) => m.name);

/** Joins and, for a new person, is accepted by an admin. */
const joinAccepted = async (changes: object = {}) => {
  const first = await join(changes);
  if (first.statusCode !== 202) return first;
  await Membership.updateMany({ status: 'pending' }, { status: 'active' });
  return join(changes);
};

describe('create a family', () => {
  it('makes the creator admin and stores no plain PIN or code', async () => {
    const body = await create();
    expect(body.recoveryCode).toMatch(/^\w{4}-\w{4}-\w{4}$/);
    const stored = JSON.stringify(await Home.findOne().lean());
    expect(stored).not.toContain(sharma.pin);
    expect(stored).not.toContain(body.recoveryCode.replaceAll('-', ''));
    expect((await family(body.accessToken)).json().members).toMatchObject([
      { relation: 'dad', name: 'Ravi', admin: true, you: true },
    ]);
  });

  it('refuses a taken name, an easy PIN and an unknown relation', async () => {
    await create();
    const taken = await post('/families', { ...sharma, familyName: '  sharma   FAMILY ' });
    expect(taken.statusCode).toBe(409);
    const other = { ...sharma, familyName: 'Rao Family' };
    expect((await post('/families', { ...other, pin: '123456' })).statusCode).toBe(400);
    expect((await post('/families', { ...other, relation: 'boss' })).statusCode).toBe(400);
  });
});

describe('join a family', () => {
  it('adds a new person once, and signs the same person in again', async () => {
    const dad = await create();
    expect((await joinAccepted({ relation: 'mamma', name: 'Asha' })).statusCode).toBe(200);
    expect((await join({ relation: 'mamma', name: 'asha' })).statusCode).toBe(200);
    expect((await join({ relation: 'mamma', name: '' })).statusCode).toBe(200);
    expect(await people(dad.accessToken)).toEqual(['Ravi', 'Asha']);
  });

  it('keeps two sons apart and asks for a name when unsure', async () => {
    await create();
    await joinAccepted({ relation: 'son', name: 'Arjun' });
    await joinAccepted({ relation: 'son', name: 'Kabir' });
    expect((await join({ relation: 'son', name: '' })).json().error.code).toBe('NAME_NEEDED');
  });

  it('gives the same answer for a wrong PIN and an unknown family', async () => {
    await create();
    const wrong = await join({ pin: '111222' });
    const unknown = await join({ familyName: 'Nobody', pin: '111222' });
    expect(wrong.statusCode).toBe(401);
    expect(unknown.json()).toEqual(wrong.json());
  });

  it('locks after five wrong PINs, even against parallel guesses', async () => {
    await create();
    const results = await Promise.all(Array.from({ length: 12 }, () => join({ pin: '111222' })));
    expect(results.filter((r) => r.statusCode === 401).length).toBeLessThanOrEqual(4);
    expect((await join()).json().error.code).toBe('LOCKED');
    await Home.updateOne({}, { lockedUntil: new Date(Date.now() - 1000) });
    expect((await join()).statusCode).toBe(200);
  });
});

describe('one family cannot see another', () => {
  it('lists only its own members, whatever the request says', async () => {
    const first = await create();
    const second = await create({ ...sharma, familyName: 'Rao Family', name: 'Mohan' });
    const otherHome = await Home.findOne({ name: 'Sharma Family' });
    const response = await app.inject({
      url: `/family?homeId=${otherHome!.id}`,
      headers: { authorization: `Bearer ${second.accessToken}`, 'x-home-id': otherHome!.id },
    });
    expect(response.json().family.name).toBe('Rao Family');
    expect(await people(second.accessToken)).toEqual(['Mohan']);
    expect(await people(first.accessToken)).toEqual(['Ravi']);
  });

  it('rejects no token, a forged token and a removed member', async () => {
    const body = await create();
    expect((await family('')).statusCode).toBe(401);
    expect((await family('not.a.token')).statusCode).toBe(401);
    await Membership.updateMany({}, { status: 'removed' });
    expect((await family(body.accessToken)).statusCode).toBe(401);
  });
});

describe('sessions', () => {
  const refresh = (refreshToken: string) => post('/auth/refresh', { refreshToken });

  it('swaps the refresh token, tolerates a retry, and ends on later reuse', async () => {
    const first = await create();
    expect((await refresh(first.refreshToken)).statusCode).toBe(200);
    const second = (await refresh(first.refreshToken)).json();
    await Session.updateMany({ rotatedAt: { $ne: null } }, { rotatedAt: new Date(0) });
    expect((await refresh(first.refreshToken)).statusCode).toBe(401);
    expect((await refresh(second.refreshToken)).statusCode).toBe(401);
  });

  it('cannot be refreshed after logout', async () => {
    const first = await create();
    const logout = await post('/auth/logout', { refreshToken: first.refreshToken });
    expect(logout.statusCode).toBe(204);
    expect((await refresh(first.refreshToken)).statusCode).toBe(401);
  });
});

describe('forgotten family PIN', () => {
  const reset = (recoveryCode: string) =>
    post('/families/reset-pin', { ...sharma, recoveryCode, newPin: '739164' });

  it('sets a new PIN once per code and signs everyone else out', async () => {
    const first = await create();
    const mum = (await joinAccepted({ relation: 'mamma', name: 'Asha' })).json();
    const response = await reset(first.recoveryCode.toLowerCase());
    expect(response.statusCode).toBe(200);
    expect((await join({ pin: '739164' })).statusCode).toBe(200);
    expect((await join()).statusCode).toBe(401);
    expect((await reset(first.recoveryCode)).statusCode).toBe(401);
    const old = await post('/auth/refresh', { refreshToken: mum.refreshToken });
    expect(old.statusCode).toBe(401);
  });

  it('limits wrong recovery codes', async () => {
    const first = await create();
    for (let i = 0; i < 5; i += 1) await reset('AAAA-AAAA-AAAA');
    expect((await reset(first.recoveryCode)).statusCode).toBe(429);
  });
});

describe('asking to join', () => {
  const asha = { relation: 'mamma', name: 'Asha' };
  const status = (requestToken: string) => post('/families/join/status', { requestToken });
  const answer = (token: string, id: string, verb: 'approve' | 'decline') =>
    app.inject({
      method: 'POST',
      url: `/join-requests/${id}/${verb}`,
      headers: { authorization: `Bearer ${token}` },
    });
  const requests = async (token: string) => (await family(token)).json().requests;

  it('gives no access until an admin accepts, then signs in once', async () => {
    const dad = await create();
    const asked = await join(asha);
    expect(asked.statusCode).toBe(202);
    const { requestToken } = asked.json();
    expect(asked.json().accessToken).toBeUndefined();
    expect((await family(requestToken)).statusCode).toBe(401);
    expect((await status(requestToken)).json()).toEqual({ status: 'pending' });
    expect(await people(dad.accessToken)).toEqual(['Ravi']);

    const [waiting] = await requests(dad.accessToken);
    expect(waiting).toMatchObject(asha);
    expect((await answer(dad.accessToken, waiting.id, 'approve')).statusCode).toBe(204);

    const accepted = (await status(requestToken)).json();
    expect(accepted.status).toBe('accepted');
    expect(await people(accepted.session.accessToken)).toEqual(['Ravi', 'Asha']);
    // The waiting request is spent, and is not a sign-in by itself.
    expect((await status(requestToken)).statusCode).toBe(401);
    expect((await family(requestToken)).statusCode).toBe(401);
    expect(await requests(dad.accessToken)).toEqual([]);
  });

  it('turns a declined person away, but lets them ask again', async () => {
    const dad = await create();
    const { requestToken } = (await join(asha)).json();
    const [waiting] = await requests(dad.accessToken);
    await answer(dad.accessToken, waiting.id, 'decline');

    expect((await status(requestToken)).json()).toEqual({ status: 'declined' });
    expect((await join(asha)).statusCode).toBe(202);
    expect(await requests(dad.accessToken)).toHaveLength(1);
  });

  it('lets only an admin of that family answer', async () => {
    const dad = await create();
    const rao = await create({ ...sharma, familyName: 'Rao Family' });
    const son = (await joinAccepted({ relation: 'son', name: 'Arjun' })).json();
    await join(asha);
    const [waiting] = await requests(dad.accessToken);

    expect(await requests(son.accessToken)).toEqual([]);
    expect(await requests(rao.accessToken)).toEqual([]);
    expect((await answer(son.accessToken, waiting.id, 'approve')).statusCode).toBe(403);
    expect((await answer(rao.accessToken, waiting.id, 'approve')).statusCode).toBe(404);
    expect((await Membership.findById(waiting.id))!.status).toBe('pending');
  });

  it('limits how many can be waiting', async () => {
    await create();
    for (let i = 0; i < 10; i += 1) await join({ relation: 'other', name: `Guest ${i}` });
    const extra = await join({ relation: 'other', name: 'One more' });
    expect(extra.json().error.code).toBe('TOO_MANY_REQUESTS');
  });
});

describe('logging out as admin', () => {
  const logout = (refreshToken: string) => post('/auth/logout', { refreshToken });

  it('is allowed when alone, and refused until there is another admin', async () => {
    const dad = await create();
    const mum = (await joinAccepted({ relation: 'mamma', name: 'Asha' })).json();

    const refused = await logout(dad.refreshToken);
    expect(refused.statusCode).toBe(409);
    expect(refused.json().error.code).toBe('LAST_ADMIN');
    // Still signed in.
    expect((await post('/auth/refresh', { refreshToken: dad.refreshToken })).statusCode).toBe(200);
    expect((await logout(mum.refreshToken)).statusCode).toBe(204);

    await Membership.updateOne({ relation: 'mamma' }, { role: 'admin' });
    const again = (await join({ name: 'Ravi' })).json();
    expect((await logout(again.refreshToken)).statusCode).toBe(204);
  });
});
