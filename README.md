# Aagaaru

**A private money diary for Android.** Aagaaru reads your bank and card SMS on your phone, adds each spend, and shows where your money goes: by month, by category, regular or one-off. It suggests which card to use, reminds you of bills, and can hand a summary to your own AI assistant when you choose.

Aagaaru (ஆகாறு) means "the way money comes in". The name comes from Thirukkural 478: a small income is no loss, as long as the way money goes out is not wider than the way it comes in.

## Why it's different

| | Aagaaru | Typical money apps |
|---|---|---|
| Internet | None. The app has no internet permission. | Needs a server account |
| Your data | Encrypted database on your phone only | Copied to the company's servers |
| SMS | Bank money messages only; personal messages skipped and not kept | Often uploaded for parsing |
| AI | Your own assistant (ChatGPT, Claude or another app), only when you press Send | The company's AI, on their servers |
| Payments | Never. Advice only. | Some move money |

## What it does

- **Automatic spends** from bank and card SMS, as they arrive. Teach it any message it can't read.
- **Home** with this month's spend, a money in vs out meter, safe to spend until month end with a bill calendar, insights and questions only when something looks off (double charges and fees too).
- **Bills that close themselves** when a payment SMS or a payment email matches them.
- **Interactive charts**: touch or slide across any month to see its figures and open its spends.
- **Summary** of this month, last month, this year and last year, plus a **PDF report** to share.
- **Regular vs exceptional** spending, budgets, bills and subscriptions.
- **Pocket vs credit**: how much came from savings and how much from cards, with a simple score.
- **Best card to use**: pick your cards by name from a list built from the banks' public pages, or add your own.
- **Import** a backup or any bank CSV, with a column check before anything is added.
- **Home screen widget**, dark mode, app lock, hidden amounts, large-text support, English and Tamil (தமிழ்).
- **No account and no sign-in**: a short welcome on the phone, and Delete all my data in Settings.

## Privacy in one paragraph

Aagaaru has no internet permission, so it cannot send anything by itself. Your entries sit in an encrypted database whose key is kept in Android's Keystore. Files leave the phone only when you share them: a backup, a CSV, a PDF report, or a summary to your AI app. Card and account numbers are cut to their last 4 digits, and they are taken out of anything sent to an AI. Read the full [privacy notes](docs/PRIVACY.md).

## Install

Download the latest `Aagaaru.apk` from [Releases](../../releases/latest) on your Android phone (Android 10 or later) and open it. Android will ask you to allow installs from your browser once.

## For developers

- Kotlin, Jetpack Compose, Room on SQLCipher, WorkManager. Android 10 to 16.
- `core/` is plain Kotlin with the rules (SMS reading, rewards, insights) and its tests: `./gradlew :core:test`.
- `app/` is the Android app. CI builds it and runs screen tests and device tests on Android 14, 15 and 16, plus an upgrade test that installs over the previous release and checks no data is lost.

### Data rules for this repository

- No real transaction data, SMS text, card numbers, account numbers or exports ever go in this repo.
- Tests use masked or made-up samples only, in `test-fixtures/`.
- `.gitignore` blocks common export formats as a second line of defence.

### Logs

- `docs/RELEASES.md`: what each version changed.
- `docs/BUILD_LOG.md`: one entry per phase gate.
- `docs/PARSER_TEST_CASES.md`: one row per bank SMS format.

### Design and launch drafts

- `docs/ARCHITECTURE.md`: modules, how data comes in, where it is kept, database tables and schema history.
- `docs/PRIVACY.md`: what the app reads and keeps, and what a Play Store privacy policy still needs.
- `docs/PLAY_DATA_SAFETY.md`: draft answers for Google Play's Data safety form.
- `docs/PLAY_SMS_DECLARATION.md`: draft SMS permission declaration and demo video plan.
