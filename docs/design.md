# HomeMate design (approved)

## Architecture
Android (Compose, MVVM, repository, Retrofit, Hilt) → HTTPS JSON → Fastify
(Zod validation, auth, home scope) → service → repository (Mongoose) → MongoDB.

- Phase 1 is online only.
- Sign-in (changed 2026-12-29, replaces mobile number): family name, who you are,
  optional own name, and one 6-digit family PIN (Argon2id). Access token 15 min; refresh
  token 30 days, rotating and revocable; stored encrypted with an Android Keystore key.
- Token code is separate from the family sign-in, so another sign-in can replace it.
- `homeId` always comes from the signed-in user's membership. Every referenced
  member or record ID is checked against that home.
- MongoDB runs as a replica set so multi-document writes are transactional.
- Money-creating requests carry a unique request ID to prevent duplicates.

## Data
Money: integer paise. Calendar dates: `YYYY-MM-DD` in Asia/Kolkata. Grocery
quantities: integer thousandths.

    sessions     memberId, tokenHash, familyId (token chain), expiresAt, revokedAt, rotatedAt
    homes        name, nameKey (unique), pinHash, recoveryCodeHash, attempt counters and locks
    memberships  homeId, relation, name, nameKey, role (admin|member),
                 status (active|left|removed); unique on homeId + relation + nameKey
    bills        homeId, type, name, amountPaise, dueDate, assignedTo,
                 status (unpaid|paid), repeatsMonthly, seriesId, period, dueDay,
                 paidOn, deletedAt
    billPayments homeId, billId, amountPaise, paidOn, paidBy, recordedBy, voidedAt
    expenses     homeId, category, note, amountPaise, paidBy, date, splitType,
                 shares [{membershipId, amountPaise}], billId, purchaseId,
                 recordedBy, deletedAt
    settlements  homeId, fromMember, toMember, amountPaise, date, recordedBy,
                 status (active|rejected), rejectedBy, rejectedAt
    groceryItems homeId, name, unit, quantity, lowThreshold, onShoppingList,
                 listQuantity, deletedAt
    purchases    homeId, itemId, quantity, pricePaise, date, purchasedBy, expenseId
    activityLog  homeId, actor, action, entityType, entityId, details

Money records reference memberships. Overdue, low stock and balances
are calculated when read.

Later phases (not built): `splitType: custom`; `staff`, `attendance`,
`staffPayments`, `tasks`, `maintenanceRequests` (Phase 2); `notifications`,
`deviceTokens` (Phase 3).

## Rules
- **Uneven split:** extra paise go to members in join order.
- **Balances:** netted between each pair; partial settlement allowed.
- **Settlements:** show who recorded each one. The receiver can reject a wrong
  entry; it stays visible as rejected and no longer counts.
- **Voiding a bill payment** also removes its linked split expense. If someone in
  that split has since settled with the payer, warn with names and amounts and
  require confirmation. Balances are then recalculated, so money may be owed back.
- **Monthly bills:** one bill per series per month (unique on `homeId, seriesId,
  period`), so pay → undo → pay never duplicates. `dueDay` keeps the original
  day: a bill on the 31st falls on the last day of shorter months, then the 31st again.
- **Bills:** only the creator or an admin can edit or delete one; only the person
  who recorded a payment or an admin can undo it. A paid bill must be undone before
  it can be changed or deleted. Deleting an upcoming monthly bill stops the series.
- **Attempt limits:** PIN, recovery code and invite code. PIN: 5 wrong tries
  locks the family for 15 minutes, plus an IP limit.
- **One home per person** in Phase 1.
- **Forgotten PIN:** one-time recovery code shown when the family is created.
- **Mark paid** offers to split the bill (linked expense). Month total = all
  expenses + paid bills that were not split.
- **Groceries:** a purchase can optionally add an expense (off by default);
  +/- buttons record use.
- **Member leaves:** warned of balances; loses access at once; balances kept and
  shown as "Name (left)"; their unpaid bills become unassigned; the only admin
  must hand over first; a home closes when the last person leaves.
- **Account deletion:** removes the member's name and sessions; records show
  "Former member". Balances do not block it.
- **Roles:** everyone adds bills, expenses, groceries, marks paid and settles own
  balances. Only admins invite, reset codes, manage members, and edit or delete
  others' entries.
- **No invite codes:** people join with the family name and PIN. Anyone who knows
  both can sign in as any member, including the admin (accepted for family use).

## Screens and navigation
Not signed in → "Does your family have an account?" → Join or Create.
Otherwise bottom bar: Home, Expenses, Groceries,
Bills, More (Members, Settings, Profile, Privacy, Delete account).
Back from another tab goes Home. Unbuilt items stay hidden.

## Build order (set 2026-12-29)
1. Sign-in, family, members, admin and member roles (done)
2. Bills: pending/paid, payment history, repeat monthly (done)
3. Shared expenses: equal split, who owes whom, settle up
4. Groceries: stock, low-stock limit, shopping list, mark purchased
5. Dashboard, real data only: members; upcoming and overdue bills; pending rent;
   this month's expenses; what I owe / am owed; low groceries; recent activity;
   quick add for bill, expense, grocery
6. Settings: profile, change PIN, Family ID, leave family, delete account,
   privacy policy, logout

Bottom bar: Home, Expenses, Groceries, Bills, More (Members, Settings). Tabs
appear as they are built. Tasks, Maid and Maintenance stay hidden until Phase 2
(maintenance is still a bill type).
