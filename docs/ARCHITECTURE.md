# Aagaaru architecture and database

Last updated: 21 December 2026, for version 0.12.0. This file is the L1 item of the 1.0.0 launch track.

## In one paragraph

Aagaaru is one Android app with two Gradle modules. `core` is plain Kotlin with no Android code: it reads bank SMS text, sorts spends, finds duplicates, works out budgets, bills, rewards and suggestions, and is tested on its own. `app` is the Android side: screens (Jetpack Compose), the encrypted database (Room on SQLCipher), background jobs (WorkManager), the SMS receiver, the widget and files. The app has no INTERNET permission, so every number stays on the phone unless the user shares a file.

## Modules

```mermaid
flowchart LR
  subgraph core["core (pure Kotlin, unit tested)"]
    sms[sms: bank message parsers]
    classify[classify + names: categories, clean shop names]
    dedupe[dedupe: duplicate pairs]
    budget[budget + bills + period]
    rewards[rewards: best card]
    insights[insights + questions + report]
    suggest[suggest: category order, past entries]
    accounts[accounts: my accounts, cash, score]
    importer[importer + datasafety: backup and CSV]
    ai[ai + ilakya: summaries with numbers removed]
  end
  subgraph app["app (Android)"]
    ui[ui: Compose screens + FinanceViewModel]
    data[data: Room + SQLCipher, repository, sealed files]
    work[workers: SMS read, backup, budget check, daily summary]
    rec[receivers: SMS arrived, widget]
    lock[lock: app lock, Keystore key]
  end
  ui --> data
  work --> data
  rec --> work
  data --> core
  ui --> core
```

| Package (core) | What it does |
|---|---|
| `sms` | Turns a bank or card SMS into a spend, money in, balance or statement line. Skips OTPs, offers and personal messages. |
| `classify`, `names` | Picks a category from shop rules, and cleans raw shop text into a readable name. |
| `dedupe` | Finds the same payment seen twice (SMS and backup, SMS and email). |
| `budget`, `bills`, `period` | Monthly budgets, bills and their due dates, and the user's own month start day. |
| `rewards` | Which card earns most for a shop or category. |
| `insights`, `questions`, `report` | Month insights, questions about odd entries, the monthly report. |
| `suggest` | Category order and fill-in from earlier entries (0.11.0). |
| `datasafety` (SafeReplace) | The backup write order that always leaves a good backup (0.12.0). |
| `accounts` | Accounts the user sets up, cash in hand, and the plain-rules account score (0.11.0). |
| `importer`, `datasafety` | Backup files and CSV import or export. |
| `ai`, `ilakya` | The daily summary file and the "Ask my AI" text, with card, account and phone numbers, codes and email addresses removed. |

## How data comes in

```mermaid
flowchart TD
  A[Bank SMS arrives] -->|SMS_RECEIVED, sent only by the phone| B[SmsArrivedReceiver]
  B --> C[SmsSyncWorker reads the inbox]
  O[App opened or brought back] --> C
  C --> D[core.sms parser]
  D -->|understood| E[(transactions)]
  D -->|not understood, numbers masked| F[(sms_seen)]
  G[Email file in the user's folder] --> H[Email import] --> E
  I[Backup or CSV the user picks] --> J[core.importer] --> E
  K[User adds or edits] --> E
  E --> L[core: categories, duplicates, budgets, bills, insights]
  L --> M[Screens, widget, notifications]
  L --> N[Daily summary file in the user's folder]
```

Background jobs (WorkManager, all on the phone):

| Job | When | What |
|---|---|---|
| SMS read | When an SMS arrives, when the app opens or comes back | Reads new bank SMS |
| Backup | Daily, if the user turned it on | Writes an encrypted backup to the folder they picked, keeps the newest five |
| Budget check | Every 12 hours | Budget and bill alerts |
| Daily summary | Daily, if turned on | Writes the summary file and reads the email file in the user's folder |

## Where data is kept

| Store | What | Protection |
|---|---|---|
| Room database `finance.db` | All entries and rules (tables below) | SQLCipher 4.22.0; the key is wrapped by Android Keystore |
| Sealed files in app storage | Renamed shop names, taught SMS wordings, card rules, my cards, my accounts | Encrypted with the same Keystore key |
| Settings | Switches such as app lock, hide amounts, month start day | App-private storage |
| Crash note | Code location and phone model only | App-private storage, no amounts or names |

Android cloud backup is off (`allowBackup=false`). Card and account numbers are kept as the last 4 digits only.

## Database tables (schema version 10)

The exported schemas for every version from 3 to 10 are in `app/schemas/`. Each upgrade has a written migration, and `MigrationSqlTest` checks the SQL against the exported schema. CI also installs the last release, adds data, upgrades to the new build and checks that the data is still there.

| Table | Holds |
|---|---|
| `transactions` | Every spend, money in and transfer: time, amount in paise, kind, bank, last 4, shop, category, source (SMS, email, backup, typed) |
| `transaction_edits` | The user's own changes to an entry, kept apart so a re-import never undoes them |
| `categories` | Category name, icon, colour, counted or not, regular or exceptional |
| `category_rules` | Shop to category rules |
| `category_renames` | Old category name to new |
| `class_rules`, `payee_rules` | Regular or exceptional per shop; friendly payee names |
| `budgets`, `monthly_budget`, `budget_alerts` | Budgets per category and per month, and alerts already sent |
| `bills`, `bill_alerts`, `bill_reminders` | Bills with due day and last paid, alerts sent, imported reminders |
| `duplicate_pairs` | Possible duplicates and the user's decision |
| `imports` | One row per import with counts |
| `sms_seen`, `sms_leftovers` | SMS already read and their outcome; masked text of ones not understood |
| `email_seen` | Email file entries already read |
| `question_answers` | Answers to the app's questions |
| `card_links` | Card to last 4 and statement day |
| `account_balances` | Latest balance or available limit from bank SMS |

Schema history, from the migrations in `FinanceDatabase.kt`: 2 to 3 adds `budgets` and `budget_alerts`; 3 to 4 adds `bills` and `bill_alerts`; 4 to 5 adds `counted` on categories and `transaction_edits`; 5 to 6 adds `sms_seen`; 6 to 7 adds `sms_leftovers` and `email_seen`; 7 to 8 adds `monthly_budget` and full edits (amount, shop, time, kind); 8 to 9 adds Regular or Exceptional, `class_rules` and `payee_rules`, and renames old row sources; 9 to 10 adds category colours, `category_renames`, `question_answers`, `card_links` and `account_balances`. 0.11.0 adds no table: accounts the user sets up live in a sealed file, so no upgrade is needed.

## Security in brief

- No INTERNET permission; ACCESS_NETWORK_STATE removed from the merged manifest.
- No SEND_SMS. "Check balance" only opens the phone's own SMS app with the words filled in; the user presses Send.
- The SMS receiver accepts only broadcasts from the phone's SMS service (`BROADCAST_SMS`).
- Screens show data only after the app lock. Screenshots are off by default.
- If the database key can't be read, Aagaaru first asks whether the key is really gone. Only a key Android reports as invalidated or missing, or a stored key that fails its check, counts as lost; then the data and key are set aside under dated names, never deleted. Any other error (a busy Keystore after a restart, a file read error) changes nothing and Home offers Try again. Data set aside earlier whose key opens again can be brought back from Home (0.12.0, outside audit X1, X2).
- Sealed files that exist but can't be opened stop the change instead of being read as empty, so a save never writes over them.
- Backups are written under a "-writing" name and read back before the old backup with today's name is removed, then written again under today's name (X3). Old backups are cleaned up only after a good write.
- Settings > Your data > Delete all my data removes the database, sealed files, settings and key.

## Tests and checks

- `core`: JUnit 5 unit tests for every package above.
- `app`: Robolectric tests; Android lint, where errors and a fixed list of security checks stop the build and other warnings are printed for review (only Kotlin code warnings are errors); a permission check that fails the build if INTERNET appears.
- Device tests on Android 14, 15, 16 and a 16 KB page-size image, with a scripted walk-through that takes pictures.
- Upgrade test from the previous release, with the start-up time printed.
- Every library in the release build is checked against osv.dev; a HIGH or CRITICAL advisory stops the release (`ci/osv-check.py`).
