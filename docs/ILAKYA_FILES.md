# Files shared between Aagaaru and Ilakya

Don picks one folder in Aagaaru's Settings (a Google Drive folder). Aagaaru has no internet
permission; Google Drive's own app uploads what Aagaaru writes and downloads what Ilakya writes.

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

## aagaaru-email-inbox.json (written by Ilakya)

Ilakya reads Don's bank and card emails in Gmail and lists the spends. Aagaaru reads each
`id` once. Only `id`, `time` and `amount` are required.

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
  ]
}
```

- `time` is when the payment happened, ISO 8601 with the offset.
- `cardLast4` must be the last 4 digits only. Never put a full card or account number here.
- Matching: the same amount, within 3 hours, and the same card when both name one; the closest in
  time wins. The match gets the email's shop name, and its items and reward points are added to the
  note. An email with no match becomes its own spend, marked "From email", with no category.
- A newer backup import removes email spends it already holds, as it does for SMS spends.
- Files over 2 MB, entries with no id, an unreadable time or no amount are skipped.
