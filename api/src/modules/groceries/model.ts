import mongoose, { Schema } from 'mongoose';

export const CATEGORIES = [
  'grains',
  'vegetables',
  'fruits',
  'dairy',
  'oil_spices',
  'snacks',
  'beverages',
  'cleaning',
  'personal_care',
  'other',
] as const;
export const UNITS = [
  'kg',
  'g',
  'litre',
  'ml',
  'piece',
  'packet',
  'bottle',
  'box',
  'dozen',
] as const;

const home = { type: Schema.Types.ObjectId, ref: 'Home', required: true } as const;
const member = { type: Schema.Types.ObjectId, ref: 'Membership', required: true } as const;

// Quantities are whole thousandths of the unit: 1.5 kg is 1500.
const itemSchema = new Schema(
  {
    homeId: home,
    name: { type: String, required: true },
    /** Lower-cased name and brand, so the same thing is not listed twice. */
    nameKey: { type: String, required: true },
    category: { type: String, enum: CATEGORIES, required: true },
    quantity: { type: Number, required: true },
    unit: { type: String, enum: UNITS, required: true },
    minimum: { type: Number, default: 0 },
    /** Estimated price; 0 means not given. */
    pricePaise: { type: Number, default: 0 },
    brand: { type: String, default: '' },
    notes: { type: String, default: '' },
    /** Set while the item is on the shopping list; new for every time it is added. */
    listId: { type: Schema.Types.ObjectId, default: null },
    listQuantity: { type: Number, default: 0 },
    createdBy: member,
    requestId: { type: String, required: true },
    deletedAt: { type: Date, default: null },
  },
  { timestamps: true },
);
itemSchema.index(
  { homeId: 1, nameKey: 1 },
  { unique: true, partialFilterExpression: { deletedAt: null } },
);
itemSchema.index({ homeId: 1, requestId: 1 }, { unique: true });

const purchaseSchema = new Schema(
  {
    homeId: home,
    itemId: { type: Schema.Types.ObjectId, ref: 'GroceryItem', required: true },
    /** The shopping list entry it closed. One purchase per entry. */
    listId: { type: Schema.Types.ObjectId, required: true },
    // Copied, so history still reads correctly after the item changes.
    name: { type: String, required: true },
    unit: { type: String, enum: UNITS, required: true },
    quantity: { type: Number, required: true },
    /** What was paid in total; 0 means not given. */
    pricePaise: { type: Number, default: 0 },
    date: { type: String, required: true },
    boughtBy: member,
    recordedBy: member,
    requestId: { type: String, required: true },
  },
  { timestamps: true },
);
purchaseSchema.index({ homeId: 1, listId: 1 }, { unique: true });
purchaseSchema.index({ homeId: 1, requestId: 1 }, { unique: true });
purchaseSchema.index({ homeId: 1, createdAt: -1 });

export const GroceryItem = mongoose.model('GroceryItem', itemSchema);
export const Purchase = mongoose.model('Purchase', purchaseSchema);
