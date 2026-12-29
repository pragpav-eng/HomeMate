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
                 status (active|left|removed|pending|declined),
                 awaitingSignIn; unique on homeId + relation + nameKey
    bills        homeId, type, name, amountPaise, dueDate, assignedTo,
                 status (unpaid|paid), frequency (once|weekly|monthly|yearly|custom),
                 everyDays, notes, payTo, seriesId, period, dueDay, paidOn, deletedAt
    billPayments homeId, billId, amountPaise, paidOn, paidBy, recordedBy, method
                 (upi|cash|bank), hasReceipt, voidedAt
    receipts     homeId, paymentId, image (small JPEG)
    expenses     homeId, category, note, amountPaise, paidBy, date, splitType,
                 shares [{membershipId, amountPaise}], billId, purchaseId,
                 recordedBy, deletedAt
    settlements  homeId, fromMember, toMember, amountPaise, date, recordedBy,
                 status (active|rejected), rejectedBy, rejectedAt
    groceryItems homeId, name, nameKey (unique per home while not deleted), category,
                 quantity, unit, minimum, pricePaise (estimate), brand, notes, listId,
                 listQuantity, createdBy, deletedAt
    purchases    homeId, itemId, listId (unique per home), name, unit, quantity,
                 pricePaise, date, boughtBy, recordedBy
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
- **Repeats:** the same no-duplicate rule covers weekly, yearly and every-N-days
  bills; for those the slot is the due date.
- **Paying:** HomeMate never moves money. "Pay now" opens a UPI app or a saved
  https link, showing the address to check first; the payment is then recorded and
  confirmed by the user.
- **Bill status:** overdue, due today, pending (due within 7 days), upcoming,
  paid. The "Pending" filter is every unpaid bill; the "Pending" total is what is
  due by the end of this month.
- **Bills:** only the creator or an admin can edit or delete one; only the person
  who recorded a payment or an admin can undo it. A paid bill must be undone before
  it can be changed or deleted. Deleting an upcoming monthly bill stops the series.
- **Attempt limits:** PIN, recovery code and invite code. PIN: 5 wrong tries
  locks the family for 15 minutes, plus an IP limit.
- **One home per person** in Phase 1.
- **Forgotten PIN:** one-time recovery code shown when the family is created.
- **Mark paid** offers to split the bill (linked expense). Month total = all
  expenses + paid bills that were not split.
- **Groceries:** out of stock at zero, running low at or below the minimum.
  Each shopping list entry is bought once (`listId`), so stock is never added
  twice. Everyone can add, use and shop; only the adder or an admin edits or
  deletes an item. The price paid is kept in history; linking it to an expense
  comes with phase 3.
- **Member leaves:** warned of balances; loses access at once; balances kept and
  shown as "Name (left)"; their unpaid bills become unassigned; the only admin
  must hand over first; a home closes when the last person leaves.
- **Account deletion:** removes the member's name and sessions; records show
  "Former member". Balances do not block it.
- **Roles:** everyone adds bills, expenses, groceries, marks paid and settles own
  balances. Only admins invite, reset codes, manage members, and edit or delete
  others' entries.
- **Joining:** a new person is `pending`, with no access, until an admin accepts.
  A member signing in again waits too, while any admin is signed in somewhere.
  Each waiting phone has its own request and a 4-digit check code that the admin
  compares; a newer request for the same person replaces the older one. The
  request token lasts 7 days and signs in once after approval. At most 10 wait at
  a time. A recovery-code reset still signs in directly.
- **Admin logout:** refused while others are in the family and there is no other
  admin.
- **Reminders:** local, checked about every 15 minutes (WorkManager): bills due
  tomorrow, today or overdue (8am to 10pm), join requests for admins, and the
  answer for the person waiting. No push service yet.
- **Theme:** same as the phone, light or dark, chosen in More.
- **No invite codes:** people join with the family name and PIN.
- **Known limit:** when no admin is signed in anywhere, the name and PIN alone
  sign in an existing member, so that an admin who logged out can get back in.
  An admin who loses the phone or reinstalls, with no other admin, is still
  counted as signed in for up to 30 days and needs the recovery code.

## Screens and navigation
Not signed in → "Does your family have an account?" → Join or Create.
Otherwise bottom bar: Home, Bills, Groceries,
Expenses, More (Members, Maintenance, Settings, Profile, Notifications).
Back from another tab goes Home. Unbuilt items stay hidden.

## Build order (set 2026-12-29, latest brief)
Bottom bar: Home, Bills, Groceries, Expenses, More. A tab appears when it works.

1. Navigation, dashboard, bills list, bill details, add and edit bill (built)
2. Groceries: stock, low stock, shopping list, mark purchased (built)
3. Expenses (with who owes whom and settle up), maintenance, members, activity
4. Local reminders on each phone, polish, testing, error handling. Push
   notifications (Firebase) may follow later.

Home is the household dashboard: bill totals (month, paid, pending, overdue),
upcoming bills, grocery counts (items, running low, out of stock), shopping list,
recently added or bought items, and recent activity. All from real records.

Also needed before release: settings, profile, change PIN, leave family, delete
account, privacy policy.

Cost splitting at "mark paid" is kept. Balances and settle-up screens are not
built yet (phase 3).
