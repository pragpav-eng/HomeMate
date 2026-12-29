import mongoose, { isValidObjectId, Types, type ClientSession } from 'mongoose';
import { dayOf, daysBetween, monthOf, todayInIndia } from '../../lib/dates.js';
import { AppError } from '../../lib/errors.js';
import { formatRupees, splitEqually } from '../../lib/money.js';
import { recordActivity } from '../activity/model.js';
import type { CurrentMember } from '../auth/member.js';
import { Expense, Settlement } from '../expenses/model.js';
import { Membership } from '../family/model.js';
import { people, type People } from '../family/people.js';
import { Bill, BillPayment, Receipt } from './model.js';
import { nextOccurrence, periodFor } from './recurrence.js';
import type { BillInput, PayInput } from './schema.js';

const notFound = () => new AppError(404, 'NOT_FOUND', 'Bill not found');
const notYours = () =>
  new AppError(403, 'NOT_ALLOWED', 'Only the person who added it or an admin can do this');
const isDuplicate = (error: unknown) => (error as { code?: number }).code === 11000;

type BillDoc = NonNullable<Awaited<ReturnType<typeof findBill>>>;

async function findBill(me: CurrentMember, id: string, session: ClientSession | null = null) {
  if (!isValidObjectId(id)) throw notFound();
  const bill = await Bill.findOne({
    _id: id,
    homeId: me.homeId,
    deletedAt: null,
  }).session(session);
  if (!bill) throw notFound();
  return bill;
}

/** Every member named in a request must be active in this family. */
async function requireMembers(me: CurrentMember, ids: string[]) {
  const unique = [...new Set(ids)];
  const members = await Membership.find({
    _id: { $in: unique },
    homeId: me.homeId,
    status: 'active',
  }).sort({ createdAt: 1, _id: 1 });
  if (members.length !== unique.length) {
    throw new AppError(400, 'UNKNOWN_MEMBER', 'That person is not in your family');
  }
  return members.map((m) => m._id);
}

export function billView(bill: BillDoc, me: CurrentMember, person: People, today: string) {
  return {
    id: String(bill._id),
    type: bill.type,
    name: bill.name,
    amountPaise: bill.amountPaise,
    dueDate: bill.dueDate,
    assignedTo: person(bill.assignedTo),
    status: bill.status,
    paidOn: bill.paidOn ?? null,
    frequency: bill.frequency,
    everyDays: bill.everyDays,
    notes: bill.notes,
    payTo: bill.payTo,
    dueInDays: daysBetween(today, bill.dueDate),
    overdue: bill.status === 'unpaid' && bill.dueDate < today,
    canEdit: me.role === 'admin' || me.id.equals(bill.createdBy),
  };
}

/** The money totals shown on the Bills screen and the dashboard. */
export async function billTotals(me: CurrentMember, today: string) {
  const scope = { homeId: me.homeId, deletedAt: null };
  const month = monthOf(today);
  const thisMonth = { $gte: `${month}-01`, $lte: `${month}-31` };
  const sum = (records: { amountPaise: number }[]) =>
    records.reduce((total, record) => total + record.amountPaise, 0);
  const [dueThisMonth, unpaid, payments] = await Promise.all([
    Bill.find({ ...scope, dueDate: thisMonth }),
    Bill.find({ ...scope, status: 'unpaid', dueDate: { $lte: `${month}-31` } }),
    BillPayment.find({ homeId: me.homeId, voidedAt: null, paidOn: thisMonth }),
  ]);
  return {
    monthTotalPaise: sum(dueThisMonth),
    // Everything late or due by the end of this month.
    pendingPaise: sum(unpaid),
    // The late part of what is pending.
    overduePaise: sum(unpaid.filter((bill) => bill.dueDate < today)),
    paidThisMonthPaise: sum(payments),
  };
}

const activity = (me: CurrentMember, action: string, bill: BillDoc) => ({
  homeId: me.homeId,
  actorId: me.id,
  action,
  entityType: 'bill',
  entityId: bill._id,
  details: { name: bill.name, amountPaise: bill.amountPaise },
});

/** Adds the next bill once. Paying again after an undo finds it already there. */
async function addNextBill(bill: BillDoc, session: ClientSession) {
  const next = nextOccurrence(bill);
  const assignee =
    bill.assignedTo &&
    (await Membership.exists({
      _id: bill.assignedTo,
      status: 'active',
    }).session(session));

  await Bill.updateOne(
    { homeId: bill.homeId, seriesId: bill.seriesId, period: next.period },
    {
      $setOnInsert: {
        type: bill.type,
        name: bill.name,
        amountPaise: bill.amountPaise,
        dueDate: next.dueDate,
        dueDay: bill.dueDay,
        assignedTo: assignee ? bill.assignedTo : null,
        status: 'unpaid',
        frequency: bill.frequency,
        everyDays: bill.everyDays,
        notes: bill.notes,
        payTo: bill.payTo,
        createdBy: bill.createdBy,
        requestId: `${String(bill.seriesId)}:${next.period}`,
      },
    },
    { upsert: true, session },
  );
}

/** People in the split who have settled with the payer since it was made. */
async function settledSince(
  me: CurrentMember,
  expense: {
    paidBy: Types.ObjectId;
    createdAt: Date;
    shares: { membershipId: Types.ObjectId }[];
  },
  session: ClientSession,
) {
  const others = expense.shares
    .map((share) => share.membershipId)
    .filter((id) => !id.equals(expense.paidBy));
  return Settlement.find({
    homeId: me.homeId,
    status: 'active',
    createdAt: { $gte: expense.createdAt },
    $or: [
      { fromMember: { $in: others }, toMember: expense.paidBy },
      { fromMember: expense.paidBy, toMember: { $in: others } },
    ],
  }).session(session);
}

export function createBillService() {
  async function one(me: CurrentMember, bill: BillDoc) {
    return billView(bill, me, await people(me.homeId), todayInIndia());
  }

  return {
    async list(me: CurrentMember) {
      const today = todayInIndia();
      const person = await people(me.homeId);
      const scope = { homeId: me.homeId, deletedAt: null };
      const [unpaid, paid] = await Promise.all([
        Bill.find({ ...scope, status: 'unpaid' }).sort({ dueDate: 1, _id: 1 }),
        Bill.find({ ...scope, status: 'paid' })
          .sort({ paidOn: -1, _id: -1 })
          .limit(100),
      ]);
      return {
        today,
        summary: await billTotals(me, today),
        upcoming: unpaid.map((bill) => billView(bill, me, person, today)),
        paid: paid.map((bill) => billView(bill, me, person, today)),
      };
    },

    /** One bill, with the payments of every month in its series. */
    async detail(me: CurrentMember, id: string) {
      const bill = await findBill(me, id);
      const person = await people(me.homeId);
      const payments = await BillPayment.find({
        homeId: me.homeId,
        seriesId: bill.seriesId,
      })
        .sort({ paidOn: -1, createdAt: -1 })
        .limit(60);
      const current = payments.find((p) => p.billId.equals(bill._id) && !p.voidedAt);
      const split = await Expense.exists({
        homeId: me.homeId,
        billId: bill._id,
        deletedAt: null,
      });

      return {
        bill: billView(bill, me, person, todayInIndia()),
        canUndo: !!current && (me.role === 'admin' || me.id.equals(current.recordedBy)),
        split: !!split,
        history: payments.map((p) => ({
          id: String(p._id),
          amountPaise: p.amountPaise,
          paidOn: p.paidOn,
          paidBy: person(p.paidBy),
          recordedBy: person(p.recordedBy),
          undone: !!p.voidedAt,
          method: p.method,
          hasReceipt: p.hasReceipt,
        })),
      };
    },

    async receipt(me: CurrentMember, paymentId: string) {
      const receipt = isValidObjectId(paymentId)
        ? await Receipt.findOne({ homeId: me.homeId, paymentId })
        : null;
      if (!receipt) throw new AppError(404, 'NOT_FOUND', 'Receipt not found');
      return { image: receipt.image.toString('base64') };
    },

    async create(me: CurrentMember, input: BillInput & { requestId: string }) {
      if (input.assignedTo) await requireMembers(me, [input.assignedTo]);
      const seriesId = new Types.ObjectId();
      try {
        const bill = await Bill.create({
          ...input,
          homeId: me.homeId,
          seriesId,
          period: periodFor(input.frequency, input.dueDate),
          dueDay: dayOf(input.dueDate),
          createdBy: me.id,
        });
        await recordActivity(activity(me, 'bill.added', bill));
        return one(me, bill);
      } catch (error) {
        // The same request sent twice: return the bill it already made.
        if (!isDuplicate(error)) throw error;
        const existing = await Bill.findOne({
          homeId: me.homeId,
          requestId: input.requestId,
        });
        if (!existing) throw error;
        return one(me, existing);
      }
    },

    async update(me: CurrentMember, id: string, input: BillInput) {
      const bill = await findBill(me, id);
      if (me.role !== 'admin' && !me.id.equals(bill.createdBy)) throw notYours();
      if (bill.status === 'paid') {
        throw new AppError(409, 'BILL_PAID', 'Undo the payment before changing this bill');
      }
      if (input.assignedTo) await requireMembers(me, [input.assignedTo]);
      // Keep "the 31st" when only other details change on a short month.
      if (input.dueDate !== bill.dueDate) bill.dueDay = dayOf(input.dueDate);
      // Changing between day and month repeats needs a new kind of slot.
      const slotKindChanged =
        periodFor(input.frequency, input.dueDate).length !== bill.period.length;
      bill.set(input);
      if (slotKindChanged) bill.period = periodFor(input.frequency, input.dueDate);
      try {
        await bill.save();
      } catch (error) {
        if (!isDuplicate(error)) throw error;
        bill.seriesId = new Types.ObjectId();
        await bill.save();
      }
      await recordActivity(activity(me, 'bill.changed', bill));
      return one(me, bill);
    },

    async remove(me: CurrentMember, id: string) {
      const bill = await findBill(me, id);
      if (me.role !== 'admin' && !me.id.equals(bill.createdBy)) throw notYours();
      const removed = await Bill.updateOne(
        { _id: bill._id, homeId: me.homeId, status: 'unpaid', deletedAt: null },
        { deletedAt: new Date() },
      );
      if (removed.modifiedCount !== 1) {
        throw new AppError(409, 'BILL_PAID', 'Undo the payment before deleting this bill');
      }
      await recordActivity(activity(me, 'bill.deleted', bill));
    },

    async pay(me: CurrentMember, id: string, input: PayInput) {
      if (input.paidOn > todayInIndia()) {
        throw new AppError(400, 'FUTURE_DATE', 'Payment date cannot be in the future');
      }
      await requireMembers(me, [input.paidBy]);
      const sharers = input.splitBetween.length ? await requireMembers(me, input.splitBetween) : [];

      const image = input.receipt ? Buffer.from(input.receipt, 'base64') : null;
      if (image && !image.subarray(0, 3).equals(Buffer.from([0xff, 0xd8, 0xff]))) {
        throw new AppError(400, 'BAD_PHOTO', 'The receipt must be a photo');
      }

      await mongoose.connection.transaction(async (session) => {
        const bill = await findBill(me, id, session);
        const repeat = await BillPayment.exists({
          homeId: me.homeId,
          billId: bill._id,
          requestId: input.requestId,
        }).session(session);
        if (repeat) return;

        const claimed = await Bill.updateOne(
          { _id: bill._id, homeId: me.homeId, status: 'unpaid' },
          { status: 'paid', paidOn: input.paidOn },
          { session },
        );
        if (claimed.modifiedCount !== 1) {
          throw new AppError(409, 'ALREADY_PAID', 'This bill is already marked paid');
        }

        const payment = {
          homeId: me.homeId,
          billId: bill._id,
          seriesId: bill.seriesId,
          amountPaise: bill.amountPaise,
          paidOn: input.paidOn,
          paidBy: input.paidBy,
          recordedBy: me.id,
          requestId: input.requestId,
          method: input.method,
          hasReceipt: !!image,
        };
        const [saved] = await BillPayment.create([payment], { session });
        if (image) {
          await Receipt.create([{ homeId: me.homeId, paymentId: saved!._id, image }], { session });
        }

        if (sharers.length) {
          const expense = {
            homeId: me.homeId,
            category: bill.type,
            note: bill.name,
            amountPaise: bill.amountPaise,
            paidBy: input.paidBy,
            date: input.paidOn,
            shares: splitEqually(bill.amountPaise, sharers),
            billId: bill._id,
            recordedBy: me.id,
          };
          await Expense.create([expense], { session });
        }
        if (bill.frequency !== 'once') await addNextBill(bill, session);
        await recordActivity(activity(me, 'bill.paid', bill), session);
      });
    },

    async undoPayment(me: CurrentMember, id: string, confirm: boolean) {
      await mongoose.connection.transaction(async (session) => {
        const bill = await findBill(me, id, session);
        const payment = await BillPayment.findOne({
          homeId: me.homeId,
          billId: bill._id,
          voidedAt: null,
        }).session(session);
        if (!payment) throw new AppError(409, 'NOT_PAID', 'This bill is not marked paid');
        if (me.role !== 'admin' && !me.id.equals(payment.recordedBy)) throw notYours();

        const expense = await Expense.findOne({
          homeId: me.homeId,
          billId: bill._id,
          deletedAt: null,
        }).session(session);
        if (expense && !confirm) {
          const settled = await settledSince(me, expense, session);
          if (settled.length) {
            const person = await people(me.homeId);
            const lines = settled.map((s) => {
              const name = (id: unknown) => person(id)?.name || person(id)?.relation;
              return `${name(s.fromMember)} paid ${name(s.toMember)} ${formatRupees(s.amountPaise)}`;
            });
            throw new AppError(
              409,
              'SETTLED_WARNING',
              `Money was already settled for this split: ${lines.join(', ')}. ` +
                'If you undo, balances change and money may be owed back.',
            );
          }
        }

        payment.voidedAt = new Date();
        await payment.save({ session });
        if (expense) {
          expense.deletedAt = new Date();
          await expense.save({ session });
        }
        bill.status = 'unpaid';
        bill.paidOn = null;
        await bill.save({ session });
        await recordActivity(activity(me, 'bill.payment_undone', bill), session);
      });
    },
  };
}
