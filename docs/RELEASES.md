# Aagaaru release log

One row per build Don can install. Small numbered releases with a short note (kaizen).
Two numbers come from this log (Google's DORA measures):
- **Change failure rate** = releases that caused a problem on Don's phone ÷ all releases.
- **Time to restore** = from Don's report to an installable fix.

| Version | Date (IST) | CI run | What changed | Problem on Don's phone? | Fixed in | Time to restore |
| --- | --- | --- | --- | --- | --- | --- |
| 0.1.0 | 18 Dec 2026 | 50301410236 | First install: import, lock, duplicates, budgets, report, bills; fixed signing key | Yes: closed on "Choose backup file" (vivo phone, reported 22:45) | 0.1.1 | about 1 hour (installable at 23:44) |
| 0.1.1 | 18 Dec 2026 | 50356022845 | Picker crash fixed (fragment 1.8.5); crash report; renamed Aagaaru; full-size import test on Android 14, 15, 16 | Not yet known | | |
| 0.2.0 | 19 Dec 2026 | 50402235351 (replaces 50364801620) | Thick and thin app icon, Aagaaru design system (Inter on Apple sizes, light and dark), start-up screen, signature moments on Today, Import, Review and Bills. Rebuilt on 19 Dec after a later run failed on Android 16: two test-timing fixes, and the database key is now replaced once if the Keystore key is unusable | No crash; Don found the layout poor next to the backup file's (19 Dec, 09:22) | 0.3.0 | about 1 hour 55 minutes (installable at 10:51) |
| 0.3.0 | 19 Dec 2026 | 50447386347 | the layout: side menu, Home cards in this order (Expenses with 6-month trend and % of monthly average, Budgets with safe to spend per day, Latest transactions, Cash and Accounts, Bills), Expenses donut, bars and list, category page with its own trend, Transactions with search and category change, Categories with "Counted in reports", Accounts, + button for own spends. Database v5 keeps category changes across backup imports. Twelve category colours, one rounded icon family | Not yet known | | |

**So far:** 4 releases, 2 caused a problem (change failure rate 50%): one crash, one layout Don rejected. Time to restore: about 1 hour, then about 2 hours.

## Rules for every release
1. Every check passes before the build can be installed (jidoka): unit and screen tests, lint, device tests on Android 14, 15 and 16. The installable file only appears after all of them pass.
2. Any crash on Don's phone leaves a report he can copy from the app (andon).
3. Compiler warnings and lint errors stop the build (poka-yoke).
4. A crash Don reports first becomes a test that fails, then gets fixed.
5. Each version that passes every check is published as a GitHub Release with the APK attached. The newest is always at https://github.com/Inbakumar1/finance-app/releases/latest/download/Aagaaru.apk (private repo: sign in to GitHub first).

## Failed runs and what fixed them
| Date | Run | What failed | Cause | Fix | Time to fix |
| --- | --- | --- | --- | --- | --- |
| 18 Dec 2026 | 50366780117 | Android 16 device test | Test waited for screen focus after the file picker (test-only stall) | Check the picker intent without waiting for focus | 19 Dec, same morning |
| 19 Dec 2026 | 50399008026 | Android 15 lost-key test | Keystore key unusable (KeyPermanentlyInvalidatedException) left the database unopenable | Replace the Keystore key once and retry | about 30 minutes |
| 19 Dec 2026 | 50400650952 | Android 16 device test | Test tapped the budgets button before it turned on | Wait for the button to turn on | about 20 minutes |
| 19 Dec 2026 | 50443822575 | Schema check; Android 14, 15, 16 device tests | Database v5 schema not yet in the repo; add-spend Save button below the screen on small phones; two test checks matched whole text | Schema committed; Save moved to the sheet's top; checks match part of the text | about 20 minutes |
| 19 Dec 2026 | 50445291559 | Big-import device test on 14, 15, 16 | Test typed into search after scrolling it away; bills list longer than the screen | Type before scrolling; wait for the bills list's first section | about 15 minutes |
| 19 Dec 2026 | 50446240241 | Android 14 big-import test | Smaller screen: one swipe went past the Budgets card | Scroll to the Budgets card by name | about 15 minutes |
