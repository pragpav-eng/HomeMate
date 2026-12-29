import { MongoMemoryReplSet } from 'mongodb-memory-server';
import mongoose from 'mongoose';
import { afterAll, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { buildApp } from '../src/app.js';
import { Activity } from '../src/modules/activity/model.js';
import { Session } from '../src/modules/auth/model.js';
import { Home, Membership, SignInRequest } from '../src/modules/family/model.js';

let database: MongoMemoryReplSet;
let app: ReturnType<typeof buildApp>;

beforeAll(async () => {
  database = await MongoMemoryReplSet.create({ replSet: { count: 1 } });
  await mongoose.connect(database.getUri());
  await Promise.all([Home.init(), Membership.init(), Activity.init(), Session.init()]);
});

afterAll(async () => {
  await mongoose.disconnect();
  await database.stop();
});

beforeEach(async () => {
  await Promise.all([
    Home.deleteMany({}),
    Membership.deleteMany({}),
    Session.deleteMany({}),
    Activity.deleteMany({}),
  ]);
  app = buildApp({ jwtSecret: 'test-secret-that-is-at-least-32-characters' });
});

interface Person {
  accessToken: string;
  refreshToken: string;
  id: string;
}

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
  const members = (await list(body.accessToken)).json().members;
  return { ...body, id: members.find((m: { you: boolean }) => m.you).id };
}
const createFamily = (name: string) => signIn('/families', name, 'dad');
const joinFamily = (name: string, relation: string) => signIn('/families/join', name, relation);

const headers = (who: Person | string) => ({
  authorization: `Bearer ${typeof who === 'string' ? who : who.accessToken}`,
});
const list = (who: Person | string) => app.inject({ url: '/family', headers: headers(who) });
const setRole = (as: Person, id: string, role: string) =>
  app.inject({
    method: 'PUT',
    url: `/members/${id}/role`,
    headers: headers(as),
    payload: { role },
  });
const remove = (as: Person, id: string) =>
  app.inject({ method: 'DELETE', url: `/members/${id}`, headers: headers(as) });
const roleOf = async (person: Person) => (await Membership.findById(person.id))?.role;

describe('roles', () => {
  it('lets an admin promote and demote, and records it', async () => {
    const dad = await createFamily('Sharma Family');
    const mum = await joinFamily('Sharma Family', 'mamma');

    expect((await setRole(dad, mum.id, 'admin')).statusCode).toBe(204);
    expect((await setRole(mum, dad.id, 'member')).statusCode).toBe(204);
    expect(await roleOf(dad)).toBe('member');
    expect(await Activity.countDocuments({ action: /made_/ })).toBe(2);
  });

  it('refuses a plain member', async () => {
    const dad = await createFamily('Sharma Family');
    const son = await joinFamily('Sharma Family', 'son');

    expect((await setRole(son, son.id, 'admin')).statusCode).toBe(403);
    expect((await remove(son, dad.id)).statusCode).toBe(403);
  });

  it('always keeps one admin, even when two act at once', async () => {
    const dad = await createFamily('Sharma Family');
    expect((await setRole(dad, dad.id, 'member')).json().error.code).toBe('LAST_ADMIN');

    const mum = await joinFamily('Sharma Family', 'mamma');
    await setRole(dad, mum.id, 'admin');
    await Promise.all([setRole(dad, mum.id, 'member'), setRole(mum, dad.id, 'member')]);
    expect(await Membership.countDocuments({ role: 'admin', status: 'active' })).toBe(1);
  });
});

describe('removing a member', () => {
  it('signs them out and keeps their record', async () => {
    const dad = await createFamily('Sharma Family');
    const son = await joinFamily('Sharma Family', 'son');

    expect((await remove(dad, son.id)).statusCode).toBe(204);
    expect((await list(son)).statusCode).toBe(401);
    const refresh = await app.inject({
      method: 'POST',
      url: '/auth/refresh',
      payload: { refreshToken: son.refreshToken },
    });
    expect(refresh.statusCode).toBe(401);
    expect((await list(dad)).json().members).toHaveLength(1);
    expect((await Membership.findById(son.id))?.status).toBe('removed');
  });
});

describe('one family cannot change another', () => {
  it('treats another family’s member as not found', async () => {
    const sharma = await createFamily('Sharma Family');
    const sharmaSon = await joinFamily('Sharma Family', 'son');
    const rao = await createFamily('Rao Family');

    expect((await setRole(rao, sharmaSon.id, 'admin')).statusCode).toBe(404);
    expect((await remove(rao, sharmaSon.id)).statusCode).toBe(404);
    expect((await remove(rao, sharma.id)).statusCode).toBe(404);
    expect(await roleOf(sharmaSon)).toBe('member');
    expect((await list(sharma)).json().members).toHaveLength(2);
  });
});
