import { randomUUID } from 'node:crypto';
import { MongoMemoryReplSet } from 'mongodb-memory-server';
import mongoose from 'mongoose';
import { afterAll, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { buildApp } from '../src/app.js';
import { Membership, SignInRequest } from '../src/modules/family/model.js';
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

const billBody = (changes: object = {}) => ({
  type: 'rent',
  name: 'House rent',
  amountPaise: 10_000,
  dueDate: '2026-01-31',
  assignedTo: null,
  frequency: 'once',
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
    const january = await addBill(dad, { frequency: 'monthly' });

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
    expect(detail.history.map((p: { undone: boolean }) => p.undone).sort()).toEqual([false, true]);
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

describe('repeat options', () => {
  const nextDue = async (changes: object) => {
    const dad = await createFamily('Sharma Family');
    const bill = await addBill(dad, changes);
    await pay(dad, bill.id);
    await undo(dad, bill.id);
    await pay(dad, bill.id);
    return (await list(dad)).upcoming.map((b: { dueDate: string }) => b.dueDate);
  };

  it('repeats weekly, yearly and every few days, without duplicates', async () => {
    expect(await nextDue({ frequency: 'weekly' })).toEqual(['2026-02-07']);
    await mongoose.connection.dropDatabase();
    expect(await nextDue({ frequency: 'custom', everyDays: 45 })).toEqual(['2026-03-17']);
    await mongoose.connection.dropDatabase();
    expect(await nextDue({ frequency: 'yearly', dueDate: '2028-02-29' })).toEqual(['2029-02-28']);
  });

  it('can change from monthly to weekly', async () => {
    const dad = await createFamily('Sharma Family');
    const bill = await addBill(dad, { frequency: 'monthly' });
    const changed = billBody({ frequency: 'weekly' });
    expect((await call(dad, 'PUT', `/bills/${bill.id}`, changed)).statusCode).toBe(200);
    await pay(dad, bill.id);
    expect((await list(dad)).upcoming[0].dueDate).toBe('2026-02-07');
  });

  it('needs a day count for a custom repeat', async () => {
    const dad = await createFamily('Sharma Family');
    const body = billBody({ frequency: 'custom' });
    expect((await call(dad, 'POST', '/bills', body)).statusCode).toBe(400);
  });
});

describe('payment details', () => {
  const photo = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3]).toString('base64');

  it('keeps notes, method and receipt, and hides the receipt from others', async () => {
    const dad = await createFamily('Sharma Family');
    const rao = await createFamily('Rao Family');
    const bill = await addBill(dad, {
      type: 'other',
      notes: 'Flat 4',
      payTo: 'owner@okbank',
    });
    expect((await pay(dad, bill.id, { method: 'upi', receipt: photo })).statusCode).toBe(204);

    const detail = (await call(dad, 'GET', `/bills/${bill.id}`)).json();
    expect(detail.bill).toMatchObject({
      notes: 'Flat 4',
      payTo: 'owner@okbank',
    });
    expect(detail.history[0]).toMatchObject({
      method: 'upi',
      hasReceipt: true,
    });

    const url = `/receipts/${detail.history[0].id}`;
    expect((await call(dad, 'GET', url)).json().image).toBe(photo);
    expect((await call(rao, 'GET', url)).statusCode).toBe(404);
  });

  it('refuses unsafe links and files that are not photos', async () => {
    const dad = await createFamily('Sharma Family');
    for (const payTo of ['http://pay.example.com', 'javascript:alert(1)', 'tel:123']) {
      expect((await call(dad, 'POST', '/bills', billBody({ payTo }))).statusCode).toBe(400);
    }
    const bill = await addBill(dad);
    const notPhoto = Buffer.from('hello').toString('base64');
    expect((await pay(dad, bill.id, { receipt: notPhoto })).statusCode).toBe(400);
  });
});

describe('home summary', () => {
  const home = async (who: Person) => (await call(who, 'GET', '/home')).json();

  it('shows the late part of what is pending, the same as the bills screen', async () => {
    const dad = await createFamily('Iyer Family');
    await addBill(dad, { amountPaise: 3_000, dueDate: '2020-01-05' });

    const { bills } = await home(dad);
    expect(bills).toMatchObject({ pendingPaise: 3_000, overduePaise: 3_000 });
    expect((await call(dad, 'GET', '/bills')).json().summary).toEqual(bills);
  });

  it('counts a split bill once and shows only this family', async () => {
    const dad = await createFamily('Sharma Family');
    const rao = await createFamily('Rao Family');
    const split = await addBill(dad, { amountPaise: 5_000 });
    const whole = await addBill(dad, { amountPaise: 2_000 });
    await addBill(dad);
    await pay(dad, split.id, { splitBetween: [dad.id] });
    await pay(dad, whole.id);

    const mine = await home(dad);
    expect(mine).toMatchObject({
      spentThisMonthPaise: 7_000,
      pendingCount: 1,
      paidCount: 2,
    });
    expect(mine.nextBills).toHaveLength(1);
    expect(mine.activity[0]).toMatchObject({ action: 'bill.paid' });
    expect(mine.bills.paidThisMonthPaise).toBe(7_000);
    expect(await home(rao)).toMatchObject({
      bills: {
        monthTotalPaise: 0,
        pendingPaise: 0,
        overduePaise: 0,
        paidThisMonthPaise: 0,
      },
      spentThisMonthPaise: 0,
      pendingCount: 0,
      nextBills: [],
    });
  });
});
