import { randomUUID } from 'node:crypto';
import { MongoMemoryReplSet } from 'mongodb-memory-server';
import mongoose from 'mongoose';
import { afterAll, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { buildApp } from '../src/app.js';
import { dayInMonth, isRealDate, nextMonth, todayInIndia } from '../src/lib/dates.js';
import { splitEqually } from '../src/lib/money.js';
import { Bill, BillPayment } from '../src/modules/bills/model.js';
import { Expense, Settlement } from '../src/modules/expenses/model.js';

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
  const body = (await app.inject({ method: 'POST', url, payload })).json();
  const family = (await call(body, 'GET', '/family')).json();
  return { ...body, id: family.members.find((m: { you: boolean }) => m.you).id };
}
const createFamily = (name: string) => signIn('/families', name, 'dad');
const joinFamily = (name: string, relation: string) => signIn('/families/join', name, relation);

const billBody = (changes: object = {}) => ({
  type: 'rent',
  name: 'House rent',
  amountPaise: 10_000,
  dueDate: '2026-01-31',
  assignedTo: null,
  repeatsMonthly: false,
  requestId: randomUUID(),
  ...changes,
});

const addBill = async (who: Person, changes: object = {}) =>
  (await call(who, 'POST', '/bills', billBody(changes))).json();

const pay = (who: Person, id: string, changes: object = {}) =>
  call(who, 'POST', `/bills/${id}/pay`, {
    requestId: randomUUID(),
    paidBy: who.id,
    paidOn: todayInIndia(),
    ...changes,
  });

const undo = (who: Person, id: string, confirm = false) =>
  call(who, 'POST', `/bills/${id}/undo-payment`, { confirm });

const list = async (who: Person) => (await call(who, 'GET', '/bills')).json();

describe('dates and money', () => {
  it('uses the last day of short months', () => {
    expect(dayInMonth('2026-02', 31)).toBe('2026-02-28');
    expect(dayInMonth('2028-02', 31)).toBe('2028-02-29');
    expect(nextMonth('2026-12')).toBe('2027-01');
    expect(isRealDate('2026-02-30')).toBe(false);
  });

  it('takes the day from India, not UTC', () => {
    expect(todayInIndia(new Date('2026-03-31T19:00:00Z'))).toBe('2026-04-01');
  });

  it('gives extra paise to the first people, keeping the total', () => {
    const shares = splitEqually(10_000, ['a', 'b', 'c']).map((s) => s.amountPaise);
    expect(shares).toEqual([3334, 3333, 3333]);
  });
});

describe('adding and paying bills', () => {
  it('marks overdue and does not add the same bill twice', async () => {
    const dad = await createFamily('Sharma Family');
    const requestId = randomUUID();
    const first = await addBill(dad, { requestId });
    const again = await addBill(dad, { requestId });

    expect(again.id).toBe(first.id);
    expect((await list(dad)).upcoming).toMatchObject([{ overdue: true, assignedTo: null }]);
  });

  it('rejects bad amounts and dates', async () => {
    const dad = await createFamily('Sharma Family');
    for (const bad of [{ amountPaise: 10.5 }, { amountPaise: 0 }, { dueDate: '2026-02-30' }]) {
      expect((await call(dad, 'POST', '/bills', billBody(bad))).statusCode).toBe(400);
    }
  });

  it('creates one next bill however often it is paid and undone', async () => {
    const dad = await createFamily('Sharma Family');
    const january = await addBill(dad, { repeatsMonthly: true });

    for (let i = 0; i < 2; i += 1) {
      expect((await pay(dad, january.id)).statusCode).toBe(204);
      expect((await undo(dad, january.id)).statusCode).toBe(204);
    }
    await pay(dad, january.id);

    const { upcoming, paid } = await list(dad);
    expect(paid).toHaveLength(1);
    expect(upcoming.map((b: { dueDate: string }) => b.dueDate)).toEqual(['2026-02-28']);

    await pay(dad, upcoming[0].id);
    expect((await list(dad)).upcoming[0].dueDate).toBe('2026-03-31');
  });

  it('cannot be paid twice, but a resent request is fine', async () => {
    const dad = await createFamily('Sharma Family');
    const bill = await addBill(dad);
    const requestId = randomUUID();

    expect((await pay(dad, bill.id, { requestId })).statusCode).toBe(204);
    expect((await pay(dad, bill.id, { requestId })).statusCode).toBe(204);
    expect((await pay(dad, bill.id)).statusCode).toBe(409);
    expect(await BillPayment.countDocuments()).toBe(1);
  });

  it('keeps the history, including undone payments', async () => {
    const dad = await createFamily('Sharma Family');
    const bill = await addBill(dad);
    await pay(dad, bill.id);
    await undo(dad, bill.id);
    await pay(dad, bill.id);

    const detail = (await call(dad, 'GET', `/bills/${bill.id}`)).json();
    expect(detail.history.map((p: { undone: boolean }) => p.undone).sort()).toEqual([
      false,
      true,
    ]);
  });

  it('must be unpaid to change or delete', async () => {
    const dad = await createFamily('Sharma Family');
    const bill = await addBill(dad);
    await pay(dad, bill.id);
    expect((await call(dad, 'DELETE', `/bills/${bill.id}`)).statusCode).toBe(409);
    await undo(dad, bill.id);
    expect((await call(dad, 'DELETE', `/bills/${bill.id}`)).statusCode).toBe(204);
    expect((await list(dad)).upcoming).toEqual([]);
  });
});

describe('splitting a paid bill', () => {
  it('adds a shared expense and removes it on undo', async () => {
    const dad = await createFamily('Sharma Family');
    const mum = await joinFamily('Sharma Family', 'mamma');
    const son = await joinFamily('Sharma Family', 'son');
    const bill = await addBill(dad);

    await pay(dad, bill.id, { splitBetween: [son.id, mum.id, dad.id] });
    const expense = await Expense.findOne({ deletedAt: null });
    expect(expense!.shares.map((s) => [String(s.membershipId), s.amountPaise])).toEqual([
      [dad.id, 3334],
      [mum.id, 3333],
      [son.id, 3333],
    ]);

    await undo(dad, bill.id);
    expect(await Expense.countDocuments({ deletedAt: null })).toBe(0);
  });

  it('warns before undoing when money was settled', async () => {
    const dad = await createFamily('Sharma Family');
    const mum = await joinFamily('Sharma Family', 'mamma');
    const bill = await addBill(dad);
    await pay(dad, bill.id, { splitBetween: [dad.id, mum.id] });
    const expense = await Expense.findOne();
    await Settlement.create({
      homeId: expense!.homeId,
      fromMember: mum.id,
      toMember: dad.id,
      amountPaise: 5000,
      date: todayInIndia(),
      recordedBy: mum.id,
    });

    const warned = await undo(dad, bill.id);
    expect(warned.json().error).toMatchObject({ code: 'SETTLED_WARNING' });
    expect(warned.json().error.message).toContain('mamma paid dad ₹50');
    expect(await Expense.countDocuments({ deletedAt: null })).toBe(1);
    expect((await undo(dad, bill.id, true)).statusCode).toBe(204);
  });
});

describe('who can change bills', () => {
  it('lets a member change only what they added', async () => {
    const dad = await createFamily('Sharma Family');
    const son = await joinFamily('Sharma Family', 'son');
    const dads = await addBill(dad);
    await pay(dad, dads.id);
    const other = await addBill(dad);

    expect((await call(son, 'DELETE', `/bills/${other.id}`)).statusCode).toBe(403);
    expect((await call(son, 'PUT', `/bills/${other.id}`, billBody())).statusCode).toBe(403);
    expect((await undo(son, dads.id)).statusCode).toBe(403);
    expect((await pay(son, other.id)).statusCode).toBe(204);
  });

  it('unassigns unpaid bills of a removed member', async () => {
    const dad = await createFamily('Sharma Family');
    const son = await joinFamily('Sharma Family', 'son');
    await addBill(dad, { assignedTo: son.id });
    await call(dad, 'DELETE', `/members/${son.id}`);
    expect((await list(dad)).upcoming[0].assignedTo).toBeNull();
  });
});

describe('one family cannot touch another', () => {
  it('cannot read, change, pay, undo or delete another family’s bill', async () => {
    const sharma = await createFamily('Sharma Family');
    const rao = await createFamily('Rao Family');
    const bill = await addBill(sharma);
    const url = `/bills/${bill.id}`;

    expect((await list(rao)).upcoming).toEqual([]);
    expect((await call(rao, 'GET', url)).statusCode).toBe(404);
    expect((await call(rao, 'PUT', url, billBody())).statusCode).toBe(404);
    expect((await pay(rao, bill.id)).statusCode).toBe(404);
    expect((await call(rao, 'DELETE', url)).statusCode).toBe(404);
    await pay(sharma, bill.id);
    expect((await undo(rao, bill.id, true)).statusCode).toBe(404);
    expect((await Bill.findById(bill.id))!.status).toBe('paid');
  });

  it('cannot name another family’s member', async () => {
    const sharma = await createFamily('Sharma Family');
    const rao = await createFamily('Rao Family');
    const bill = await addBill(sharma);

    const assign = billBody({ assignedTo: rao.id });
    expect((await call(sharma, 'POST', '/bills', assign)).statusCode).toBe(400);
    expect((await pay(sharma, bill.id, { paidBy: rao.id })).statusCode).toBe(400);
    expect((await pay(sharma, bill.id, { splitBetween: [rao.id] })).statusCode).toBe(400);
    expect(await Expense.countDocuments()).toBe(0);
  });
});
