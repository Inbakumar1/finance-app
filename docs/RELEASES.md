# Aagaaru release log

One row per build Don can install. Small numbered releases with a short note (kaizen).
Two numbers come from this log (Google's DORA measures):
- **Change failure rate** = releases that caused a problem on Don's phone ÷ all releases.
- **Time to restore** = from Don's report to an installable fix.

| Version | Date (IST) | CI run | What changed | Problem on Don's phone? | Fixed in | Time to restore |
| --- | --- | --- | --- | --- | --- | --- |
| 0.1.0 | 18 Dec 2026 | 50301410236 | First install: import, lock, duplicates, budgets, report, bills; fixed signing key | Yes: closed on "Choose backup file" (reported 22:45) | 0.1.1 | about 1 hour (installable at 23:44) |
| 0.1.1 | 18 Dec 2026 | 50356022845 | Picker crash fixed (fragment 1.8.5); crash report; renamed Aagaaru; full-size import test on Android 14, 15, 16 | Not yet known | | |
| 0.2.0 | 19 Dec 2026 | 50402235351 (replaces 50364801620) | Thick and thin app icon, Aagaaru design system (Inter on Apple sizes, light and dark), start-up screen, signature moments on Today, Import, Review and Bills. Rebuilt on 19 Dec after a later run failed on Android 16: two test-timing fixes, and the database key is now replaced once if the Keystore key is unusable | No crash; Don found the layout poor next to the backup file's (19 Dec, 09:22) | 0.3.0 | about 1 hour 55 minutes (installable at 10:51) |
| 0.3.0 | 19 Dec 2026 | 50447386347 | the layout: side menu, Home cards in this order (Expenses with 6-month trend and % of monthly average, Budgets with safe to spend per day, Latest transactions, Cash and Accounts, Bills), Expenses donut, bars and list, category page with its own trend, Transactions with search and category change, Categories with "Counted in reports", Accounts, + button for own spends. Database v5 keeps category changes across backup imports. Twelve category colours, one rounded icon family | Not yet known | | |
| 0.4.0 | 19 Dec 2026 | 50458366450 | Reads bank SMS on the phone (HDFC, ICICI, SBI and SBI Card, Axis, Kotak, IndusInd and others): first read back to the newest imported spend, then each new SMS within seconds; skips spends the other app has; a newer backup import removes SMS copies; "Not understood" list; Bank SMS screen; side menu scrolls. Still no internet permission. Published as release v0.4.0 | Not yet known | | |
| 0.5.0 | 19 Dec 2026 | 50473102624 | Don's 14-item feedback list, approved before building: Aagaaru meter (money in against out) with Kural 478 on Home; Best card to use; Subscription finder; progress rings on budgets, a chart of bank SMS read, icons on account and bill rows; HDFC "Txn … On HDFC Bank Card" SMS read, and "Not understood" SMS read again with the new rules; Settings with Allow screenshots (on while testing); daily summary for Ilakya written to a folder Don picks, and Ilakya's bank email file read and matched to spends. Database v7. Still no internet permission | Not yet known | | |
| 0.6.0 | 19 Dec 2026 | 50493558543 | 26 approved changes: phase 1 (meter rounding and surplus, Kural card, fixed monthly budget card, classic Add transaction with keypad +, category picker, #tags, quick filters, icon set, Settings: hide amounts, app lock, theme, fade-out) plus password-locked backup and restore, CSV export, edit any field, SMS cleanup only on card or reference match, one 10-minute duplicate window, Not understood count on Home. Database v8. Real backup, uninstall, reinstall, restore check passed on Android 15 | Build, Android 14, 15, 16 pass; ps16k fails (not blocking) |
| 0.7.0 | 21 Dec 2026 | 50711415843 | 22 approved changes: release build with the same key, screenshots off by default, 5 bottom tabs, own-account transfers kept out of spends, phone setup checklist with battery and auto-start, health banner, search with filters, Regular/Exceptional card with refunds this month, compare with another app, month start day and cash settings, fake colour-code categories removed, most-used categories first, + button off the last row. Best card reads a card rules file picked on the phone. Database v9 | Not yet known | | |

**So far:** 6 releases, 2 caused a problem (change failure rate 40%): one crash, one layout Don rejected. Time to restore: about 1 hour, then about 2 hours.

## Rules for every release
1. Every check passes before the build can be installed (jidoka): unit and screen tests, lint, device tests on Android 14, 15 and 16. The installable file only appears after all of them pass.
2. Any crash on Don's phone leaves a report he can copy from the app (andon).
3. Compiler warnings and lint errors stop the build (poka-yoke).
4. A crash Don reports first becomes a test that fails, then gets fixed.
5. Each version that passes every check is published as a GitHub Release with the APK attached. The newest is always at https://github.com/Inbakumar1/finance-app/releases/latest/download/Aagaaru.apk.

## Failed runs and what fixed them
| Date | Run | What failed | Cause | Fix | Time to fix |
| --- | --- | --- | --- | --- | --- |
| 18 Dec 2026 | 50366780117 | Android 16 device test | Test waited for screen focus after the file picker (test-only stall) | Check the picker intent without waiting for focus | 19 Dec, same morning |
| 19 Dec 2026 | 50399008026 | Android 15 lost-key test | Keystore key unusable (KeyPermanentlyInvalidatedException) left the database unopenable | Replace the Keystore key once and retry | about 30 minutes |
| 19 Dec 2026 | 50400650952 | Android 16 device test | Test tapped the budgets button before it turned on | Wait for the button to turn on | about 20 minutes |
| 19 Dec 2026 | 50443822575 | Schema check; Android 14, 15, 16 device tests | Database v5 schema not yet in the repo; add-spend Save button below the screen on small phones; two test checks matched whole text | Schema committed; Save moved to the sheet's top; checks match part of the text | about 20 minutes |
| 19 Dec 2026 | 50445291559 | Big-import device test on 14, 15, 16 | Test typed into search after scrolling it away; bills list longer than the screen | Type before scrolling; wait for the bills list's first section | about 15 minutes |
| 19 Dec 2026 | 50446240241 | Android 14 big-import test | Smaller screen: one swipe went past the Budgets card | Scroll to the Budgets card by name | about 15 minutes |
| 19 Dec 2026 | 50456459790, 50456670164 | Build | Kotlin smart cast on a value from :core; lint wanted telephony marked optional for SMS permissions; schema v6 not yet in the repo | Local copy of the value; uses-feature telephony required=false; schema committed | about 15 minutes |
| 19 Dec 2026 | 50457170142 | Android 15 and 16 device tests | Side menu didn't scroll, so "Bank SMS" was below a short screen; SMS test opened a second database helper that made its own key | Menu scrolls; test uses the app's one repository | about 15 minutes |
| 19 Dec 2026 | 50471825581, 50472554342 | Schema check; menu smoke test on Android 14, 15, 16 | Database v7 schema not yet in the repo; the Best card list sat below a small screen | Schema committed; test scrolls the page to the list | about 25 minutes |
| 19 Dec 2026 | 50488676811 to 50492117936 | Build; device tests on 14, 15, 16 | New tests landed outside their class; schema v8 not in the repo; .gitignore's backup*/ hid the backup code; lint on produceState; the + button test swiped from the top bar; the budget total sat below the new monthly card | Tests moved into the class; schema committed; code moved to datasafety packages; state set in LaunchedEffect; swipe starts inside the list; test scrolls to the total | about 75 minutes |
| 21 Dec 2026 | 50711415843 (first try) | Screen tests in the build job | Test library could not download its Android files from Maven (network, nothing in the code) | Reran the failed job, which passed | about 10 minutes |
