# Files shared between Aagaaru and Don's assistants

Don picks one folder in Aagaaru's Settings (a Google Drive folder). Aagaaru has no internet
permission; Google Drive's own app uploads what Aagaaru writes and downloads the email file.

## aagaaru-daily-summary.json (written by Aagaaru)

Written each morning early each morning (Android may run it later) and whenever Don taps
"Share now". Replaced each time. Amounts are rupees. It never holds card or account numbers,
balances, OTPs or SMS text; digit runs of 3 or more are removed from every name.

```json
{
  "from": "Aagaaru",
  "version": 1,
  "writtenAt": "2026-12-20T04:15:00+05:30",
  "note": "Amounts in rupees. No card numbers, account numbers, balances or OTPs.",
  "month": { "name": "December 2026", "moneyIn": 100000.0, "moneyOut": 45000.0, "spendCount": 40 },
  "yesterdaySpend": 1200.0,
  "topCategories": [ { "category": "Food", "spend": 9000.0 } ],
  "budgets": [ { "category": "Food", "budget": 15000.0, "spent": 9000.0 } ],
  "billsDueNext7Days": [ { "name": "HDFC Bank card bill", "amount": 5000.0, "due": "2026-12-25" } ],
  "subscriptionsDueNext7Days": [ { "shop": "STREAMING CO", "amount": 199.0, "due": "2026-12-22", "priceUp": false } ],
  "bankReminders": [ { "kind": "reward points expiring", "bank": "HDFC Bank", "received": "2026-12-18" } ]
}
```

`bankReminders.kind` is one of: `bill due`, `statement`, `reward points expiring`,
`insurance renewal`, `refund pending`. These come from bank SMS that aren't money; only the kind,
bank and date are kept.

## aagaaru-email-inbox.json (written by Don's daily email task)

Since 21 Dec 2026 a scheduled assistant task reads Don's payment emails each morning around
4:42 AM IST and writes this file. It is the only writer. Drive keeps a new file with the same name
each day, so Aagaaru looks the file up by name every time and takes the newest copy; it never keeps
the file's ID or link. Aagaaru reads it around 4:15 AM, again around 6:30 AM, on opening (at most
once an hour) and on Share now. Each `id` is used once. Only `id`, `time` and `amount` are required.

```json
{
  "emails": [
    {
      "id": "gmail-message-id",
      "time": "2026-12-12T09:30:00+05:30",
      "amount": 735.0,
      "cardLast4": "1234",
      "bank": "HDFC Bank",
      "merchant": "Full shop name",
      "items": ["Item one", "Item two"],
      "rewardPoints": 8
    }
  ],
  "refunds": [
    { "id": "gmail-message-id", "time": "2026-12-14T11:00:00+05:30", "amount": 299.0, "merchant": "Shop name" }
  ],
  "bills": [
    { "id": "gmail-message-id", "name": "Card bill", "bank": "Bank name", "amount": 5000.0, "due": "2026-12-25" }
  ],
  "goldRates": {
    "date": "2026-12-25", "source": "Name of the public rate page",
    "perGram24k": 7800.0, "perGram22k": 7150.0, "perGram18k": 5850.0
  }
}
```

- `goldRates` (from 1.1.0, optional): the day's gold rate per gram in rupees, read by the morning task
  from a public rate page. `date` and `perGram24k` are required; 22K and 18K follow from 24K by purity
  when missing. A 24K rate under ₹1,000 or over ₹10,00,000 a gram, or an unreadable date, is skipped.
  Aagaaru keeps the newest rates on the phone and values gold Don entered by grams and karat with them;
  a rate more than 3 days old is shown with its date. The task adds only this block: no new file, and
  the Gmail rules for the file stay as they are. (The figures above are made up.)

- `refunds` become money in as refunds, or turn a matching credit (same amount, within 3 days)
  into a refund. `bills` become bill reminders, updated by name. Both are read from 0.10.0.
- `time` is when the payment happened, ISO 8601 with the offset.
- `cardLast4` must be the last 4 digits only. Never put a full card or account number here.
- Matching: the same amount, within 3 hours, and the same card when both name one; the closest in
  time wins. The match gets the email's shop name, and its items and reward points are added to the
  note. An email with no match becomes its own spend, marked "From email", with no category.
- A newer backup import removes email spends it already holds, as it does for SMS spends.
- Files over 2 MB, entries with no id, an unreadable time or no amount are skipped. From 0.10.0
  also skipped: an id used twice in the file, an amount over ₹10 lakh, and a time more than 60
  days old or more than a day ahead. Settings shows the last read: when, and how many matched,
  new and skipped. Home warns when the file is over 26 hours old.
