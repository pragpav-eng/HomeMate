import mongoose, { isValidObjectId, Types, type ClientSession } from 'mongoose';
import { todayInIndia } from '../../lib/dates.js';
import { AppError } from '../../lib/errors.js';
import { recordActivity } from '../activity/model.js';
import type { CurrentMember } from '../auth/member.js';
import { Membership } from '../family/model.js';
import { people, type People } from '../family/people.js';
import { GroceryItem, Purchase } from './model.js';
import type { CreateItem, PurchaseInput, UpdateItem } from './schema.js';

const notFound = () => new AppError(404, 'NOT_FOUND', 'Item not found');
const notYours = () =>
  new AppError(403, 'NOT_ALLOWED', 'Only the person who added it or an admin can do this');
const alreadyListed = () =>
  new AppError(409, 'DUPLICATE_ITEM', 'This item is already in your groceries');
const isDuplicate = (error: unknown) => (error as { code?: number }).code === 11000;

const keyFor = (name: string, brand: string) =>
  `${name}|${brand}`.toLowerCase().replace(/\s+/g, ' ');

type ItemDoc = NonNullable<Awaited<ReturnType<typeof findItem>>>;

async function findItem(me: CurrentMember, id: string, session: ClientSession | null = null) {
  if (!isValidObjectId(id)) throw notFound();
  const item = await GroceryItem.findOne({ _id: id, homeId: me.homeId, deletedAt: null }).session(
    session,
  );
  if (!item) throw notFound();
  return item;
}

function statusOf(item: { quantity: number; minimum: number }) {
  if (item.quantity === 0) return 'out';
  return item.quantity <= item.minimum ? 'low' : 'in';
}

function itemView(item: ItemDoc, me: CurrentMember, person: People) {
  return {
    id: String(item._id),
    name: item.name,
    category: item.category,
    quantity: item.quantity,
    unit: item.unit,
    minimum: item.minimum,
    pricePaise: item.pricePaise,
    brand: item.brand,
    notes: item.notes,
    status: statusOf(item),
    listId: item.listId ? String(item.listId) : null,
    listQuantity: item.listQuantity,
    addedBy: person(item.createdBy),
    addedOn: todayInIndia(item.createdAt),
    canEdit: me.role === 'admin' || me.id.equals(item.createdBy),
  };
}

type PurchaseDoc = NonNullable<Awaited<ReturnType<typeof Purchase.findOne>>>;

const purchaseView = (purchase: PurchaseDoc, person: People) => ({
  id: String(purchase._id),
  itemId: String(purchase.itemId),
  name: purchase.name,
  unit: purchase.unit,
  quantity: purchase.quantity,
  pricePaise: purchase.pricePaise,
  date: purchase.date,
  boughtBy: person(purchase.boughtBy),
  recordedBy: person(purchase.recordedBy),
});

const activity = (me: CurrentMember, action: string, item: ItemDoc) => ({
  homeId: me.homeId,
  actorId: me.id,
  action,
  entityType: 'grocery',
  entityId: item._id,
  details: { name: item.name },
});

const countsOf = (items: ItemDoc[]) => ({
  total: items.length,
  low: items.filter((item) => statusOf(item) === 'low').length,
  out: items.filter((item) => statusOf(item) === 'out').length,
  shopping: items.filter((item) => item.listId).length,
});

const allItems = (me: CurrentMember) =>
  GroceryItem.find({ homeId: me.homeId, deletedAt: null }).sort({ nameKey: 1 });

/** What the dashboard shows. Every number is counted from saved items. */
export async function grocerySummary(me: CurrentMember, person: People) {
  const [items, purchases] = await Promise.all([
    allItems(me),
    Purchase.find({ homeId: me.homeId }).sort({ createdAt: -1, _id: -1 }).limit(3),
  ]);
  const added = items.map((item) => ({
    id: String(item._id),
    kind: 'added',
    name: item.name,
    person: person(item.createdBy),
    at: item.createdAt,
  }));
  const bought = purchases.map((purchase) => ({
    id: String(purchase._id),
    kind: 'bought',
    name: purchase.name,
    person: person(purchase.boughtBy),
    at: purchase.createdAt,
  }));
  const recent = [...added, ...bought]
    .sort((a, b) => b.at.getTime() - a.at.getTime())
    .slice(0, 3)
    .map(({ at, ...entry }) => ({ ...entry, date: todayInIndia(at) }));
  return { ...countsOf(items), recent };
}

export function createGroceryService() {
  async function one(me: CurrentMember, item: ItemDoc) {
    return itemView(item, me, await people(me.homeId));
  }

  return {
    async list(me: CurrentMember) {
      const [items, person] = await Promise.all([allItems(me), people(me.homeId)]);
      return { counts: countsOf(items), items: items.map((item) => itemView(item, me, person)) };
    },

    async create(me: CurrentMember, input: CreateItem) {
      const { listQuantity, ...fields } = input;
      try {
        const item = await GroceryItem.create({
          ...fields,
          nameKey: keyFor(input.name, input.brand),
          listId: listQuantity ? new Types.ObjectId() : null,
          listQuantity,
          homeId: me.homeId,
          createdBy: me.id,
        });
        await recordActivity(activity(me, 'grocery.added', item));
        return one(me, item);
      } catch (error) {
        if (!isDuplicate(error)) throw error;
        // The same request sent twice: return the item it already made.
        const existing = await GroceryItem.findOne({
          homeId: me.homeId,
          requestId: input.requestId,
        });
        if (!existing) throw alreadyListed();
        return one(me, existing);
      }
    },

    async update(me: CurrentMember, id: string, input: UpdateItem) {
      const item = await findItem(me, id);
      if (me.role !== 'admin' && !me.id.equals(item.createdBy)) throw notYours();
      item.set({ ...input, nameKey: keyFor(input.name, input.brand) });
      try {
        await item.save();
      } catch (error) {
        throw isDuplicate(error) ? alreadyListed() : error;
      }
      await recordActivity(activity(me, 'grocery.changed', item));
      return one(me, item);
    },

    async remove(me: CurrentMember, id: string) {
      const item = await findItem(me, id);
      if (me.role !== 'admin' && !me.id.equals(item.createdBy)) throw notYours();
      await GroceryItem.updateOne(
        { _id: item._id, homeId: me.homeId },
        { deletedAt: new Date(), listId: null, listQuantity: 0 },
      );
      await recordActivity(activity(me, 'grocery.deleted', item));
    },

    /** Uses up or adds stock. Done in the database, so two people never overwrite. */
    async adjust(me: CurrentMember, id: string, change: number) {
      const item = await findItem(me, id);
      const updated = await GroceryItem.findOneAndUpdate(
        { _id: item._id, homeId: me.homeId, deletedAt: null },
        [{ $set: { quantity: { $max: [0, { $add: ['$quantity', change] }] } } }],
        { returnDocument: 'after', updatePipeline: true },
      );
      if (!updated) throw notFound();
      return one(me, updated);
    },

    async addToList(me: CurrentMember, id: string, quantity: number) {
      const item = await findItem(me, id);
      const scope = { _id: item._id, homeId: me.homeId, deletedAt: null };
      // Keeps the same entry when it is already listed, so it is still bought once.
      await GroceryItem.updateOne(
        { ...scope, listId: null },
        { listId: new Types.ObjectId(), listQuantity: quantity },
      );
      await GroceryItem.updateOne(scope, { listQuantity: quantity });
      return one(me, await findItem(me, id));
    },

    async removeFromList(me: CurrentMember, id: string) {
      const item = await findItem(me, id);
      await GroceryItem.updateOne(
        { _id: item._id, homeId: me.homeId },
        { listId: null, listQuantity: 0 },
      );
    },

    /** Lists everything low or finished that is not listed yet. */
    async addLowToList(me: CurrentMember) {
      const items = await allItems(me);
      const wanted = items.filter((item) => !item.listId && statusOf(item) !== 'in');
      for (const item of wanted) {
        // Back up to the minimum, and at least one unit (500 of grams or ml).
        const least = item.unit === 'g' || item.unit === 'ml' ? 500_000 : 1000;
        const quantity = Math.max(item.minimum - item.quantity, least);
        await GroceryItem.updateOne(
          { _id: item._id, homeId: me.homeId, listId: null, deletedAt: null },
          { listId: new Types.ObjectId(), listQuantity: quantity },
        );
      }
      return { added: wanted.length };
    },

    async purchase(me: CurrentMember, id: string, input: PurchaseInput) {
      if (input.date > todayInIndia()) {
        throw new AppError(400, 'FUTURE_DATE', 'Purchase date cannot be in the future');
      }
      const buyer = await Membership.exists({
        _id: input.boughtBy,
        homeId: me.homeId,
        status: 'active',
      });
      if (!buyer) throw new AppError(400, 'UNKNOWN_MEMBER', 'That person is not in your family');

      await mongoose.connection.transaction(async (session) => {
        const item = await findItem(me, id, session);
        const repeat = await Purchase.exists({
          homeId: me.homeId,
          itemId: item._id,
          requestId: input.requestId,
        }).session(session);
        if (repeat) return;

        // Only the first person to close this list entry adds the stock.
        const claimed = await GroceryItem.updateOne(
          { _id: item._id, homeId: me.homeId, listId: input.listId, deletedAt: null },
          { $inc: { quantity: input.quantity }, $set: { listId: null, listQuantity: 0 } },
          { session },
        );
        if (claimed.modifiedCount !== 1) {
          throw new AppError(
            409,
            'ALREADY_BOUGHT',
            'This was already bought or removed from the list',
          );
        }
        const purchase = {
          homeId: me.homeId,
          itemId: item._id,
          listId: input.listId,
          name: item.name,
          unit: item.unit,
          quantity: input.quantity,
          pricePaise: input.pricePaise,
          date: input.date,
          boughtBy: input.boughtBy,
          recordedBy: me.id,
          requestId: input.requestId,
        };
        await Purchase.create([purchase], { session });
        await recordActivity(activity(me, 'grocery.bought', item), session);
      });
    },

    /** Newest first; for one item when [itemId] is given. */
    async history(me: CurrentMember, itemId?: string) {
      if (itemId && !isValidObjectId(itemId)) throw notFound();
      const purchases = await Purchase.find({
        homeId: me.homeId,
        ...(itemId ? { itemId } : {}),
      })
        .sort({ date: -1, createdAt: -1 })
        .limit(100);
      const person = await people(me.homeId);
      return { purchases: purchases.map((purchase) => purchaseView(purchase, person)) };
    },
  };
}
