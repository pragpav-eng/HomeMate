import { monthOf, todayInIndia } from '../../lib/dates.js';
import { Activity } from '../activity/model.js';
import type { CurrentMember } from '../auth/member.js';
import { Bill, BillPayment } from '../bills/model.js';
import { billTotals, billView } from '../bills/service.js';
import { Expense } from '../expenses/model.js';
import { grocerySummary } from '../groceries/service.js';
import { people } from '../family/people.js';

/** The dashboard. Every number comes from this family's saved records. */
export async function homeSummary(me: CurrentMember) {
  const today = todayInIndia();
  const month = monthOf(today);
  const thisMonth = { $gte: `${month}-01`, $lte: `${month}-31` };
  const scope = { homeId: me.homeId, deletedAt: null };

  const [person, expenses, payments, splitBills, pendingCount, nextBills, activities] =
    await Promise.all([
      people(me.homeId),
      Expense.find({ ...scope, date: thisMonth }),
      BillPayment.find({ homeId: me.homeId, voidedAt: null, paidOn: thisMonth }),
      Expense.find({ ...scope, billId: { $ne: null } }, { billId: 1 }),
      Bill.countDocuments({
        ...scope,
        status: 'unpaid',
        dueDate: { $lte: `${month}-31` },
      }),
      Bill.find({ ...scope, status: 'unpaid' })
        .sort({ dueDate: 1, _id: 1 })
        .limit(3),
      Activity.find({ homeId: me.homeId }).sort({ createdAt: -1, _id: -1 }).limit(5),
    ]);

  // A split bill is already counted as an expense.
  const split = new Set(splitBills.map((expense) => String(expense.billId)));
  const unsplit = payments.filter((payment) => !split.has(String(payment.billId)));
  const sum = (records: { amountPaise: number }[]) =>
    records.reduce((total, record) => total + record.amountPaise, 0);

  return {
    bills: await billTotals(me, today),
    groceries: await grocerySummary(me, person),
    spentThisMonthPaise: sum(expenses) + sum(unsplit),
    pendingCount,
    paidCount: payments.length,
    nextBills: nextBills.map((bill) => billView(bill, me, person, today)),
    activity: activities.map((entry) => {
      const details = (entry.details ?? {}) as {
        name?: string;
        amountPaise?: number;
      };
      return {
        id: String(entry._id),
        action: entry.action,
        actor: person(entry.actorId),
        target: entry.entityType === 'member' ? person(entry.entityId) : null,
        name: details.name ?? '',
        date: todayInIndia(entry.createdAt),
      };
    }),
  };
}
