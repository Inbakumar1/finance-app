# Aagaaru privacy notes

Last updated: 21 December 2026, for version 0.12.0.

## The short version

Aagaaru keeps your money data on your phone. It has no internet permission, so it can't upload anything. Nothing leaves the phone unless you share a file or a summary yourself.

## What Aagaaru reads

- **SMS**, only with your permission. Aagaaru looks for messages from banks and card companies about money. Personal messages, one-time passwords and offers are skipped and not kept. For a bank message it can't read, it keeps a copy with long numbers masked, so you can teach it or dismiss it.
- **Files you pick**: a backup, a CSV export or a card rules file. Only the one file you choose.
- **A folder you pick** for backups or the daily summary file. If you set up a daily email task with your own assistant, Aagaaru also reads the email file it leaves in that folder: payments, refunds and bills, with card numbers cut to the last 4 digits.

## What Aagaaru stores, and where

- Your entries, categories, budgets, bills and settings, in an encrypted database (SQLCipher) on the phone. Its key is protected by Android's Keystore.
- Card and account numbers are cut to their last 4 digits.
- A few small files beside the database (shop names you renamed, SMS wordings you taught, your card list, the accounts and cash you set up, and the widget's figures), sealed with the same Keystore key.
- Everything stays until you delete it. Backups keep your newest five.
- A short note on why the app last closed, if it crashed. It holds code locations and the phone model only, never amounts, names or numbers.

## What leaves the phone, and only when you choose

| You do this | What goes | Where |
|---|---|---|
| Backup | Encrypted file, locked with your password | The folder you picked |
| Export CSV | Your entries as a spreadsheet | The file you create |
| PDF report | Totals, categories and shop names | The file you create |
| Daily summary | This month's totals, budgets and bills due | The folder you picked. If that folder is in Google Drive, the Drive app uploads the file to Google's cloud, where your assistant reads it. |
| Ask my AI | The summary text you see on screen, with card, account and phone numbers, codes and email addresses taken out | The AI app you pick (ChatGPT, Claude or another) |
| Send feedback | App version, phone model and what you type | The mail or chat app you pick |

Once a file or text reaches another app, that app's own privacy terms apply.

## What Aagaaru never does

- It never connects to the internet, shows ads or tracks you.
- It never pays, moves or holds money. It only advises.
- It never sends your SMS anywhere, and it cannot send SMS at all. "Check balance" only opens your own SMS app with the bank's words filled in; you press Send.

## Your controls

- Turn SMS reading off in Android's app settings at any time.
- Settings: app lock, hide amounts, screenshots (off by default). With the app lock on, the Home screen widget shows ₹ •••• unless you choose to show amounts there.
- Spends and refunds that come only from the email file wait on the Questions card and count only after you keep them. Settings can undo everything the last email read changed: entries it added, names and refunds it set, and bills.
- My AI and automation are off until you turn them on.
- The app's screens open your data only after the app lock; bank SMS reading, backups and the daily summary still run in the background while it is locked.
- Settings > Your data > **Delete all my data** removes every entry, rule and setting from the phone, with the key that locks them. Uninstalling does the same.
- Backups and files in your Drive folder are yours and stay until you delete them.

## How long data is kept

Everything stays on the phone until you delete it, use Delete all my data, or uninstall. Aagaaru keeps no copy anywhere else.

## Contact

Use Help, then Send feedback, in the app.

## Before this is used as the Play Store privacy policy (1.0.0 track, L5)

Checked against Google Play's rules on 21 December 2026. Still needed:

- A public web page for the policy. Google asks for a link, and the Data safety form can't be finished without one. Publishing it is a decision for the app owner.
- A contact address for privacy questions that is meant to be public. The in-app feedback route alone is not enough for the store.
- The developer name as it will show on the store listing.

Already covered: what is read, how it is used, that nothing is shared, how it is kept and protected, how long it is kept, and how to delete it.
