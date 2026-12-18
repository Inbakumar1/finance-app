# Build log

One entry per gate. Each entry lists the date, the gate, the numbers measured and the test run behind them.

| Date | Gate | Result | Evidence |
| --- | --- | --- | --- |
| 2026-12-18 | Phase 0 started | Plan locked; repository created | - |
| 2026-12-18 | Core module: backup importer, duplicate check, reward engine | 16 unit tests pass on synthetic data. Local smoke run on a real backup (file and counts not in repo) | `gradle :core:test`; `BACKUP_CSV=<path> gradle :core:test --tests '*RealBackupSmokeTest*'` |
| 2026-12-18 | Reward rules draft | Card rules from banks' public terms, read 18 Dec 2026 | `core/src/main/resources/rewards/reward-rules-draft-2026-12-18.json` |
| 2026-12-18 | Android app scaffold | First screen, no internet permission, screenshots blocked, cloud backup excluded. Compiled by GitHub Actions only (Google's Android repository is not reachable from the build machine used here) | `.github/workflows/build.yml` |
| 2026-12-18 | Encrypted storage and backup import screen | Room database on SQLCipher; 32-byte random key wrapped by an AES-256-GCM key held in the Android Keystore, stored in the no-backup folder. Import uses the system file picker (no storage permission), replaces earlier imported rows in one transaction, and shows counts plus possible duplicates. Today screen shows this month's spend and recent spends. 5 app unit tests on mapping and month boundaries | `./gradlew :app:testDebugUnitTest :app:assembleDebug` in GitHub Actions |
| 2026-12-18 | App lock | Locked on every fresh start and after 60 seconds away; fingerprint or face, phone PIN as backup (Android 11+ strong biometrics only). Rotation does not lock. If the phone has no screen lock, the app says so and lets Don in. 5 lock-rule unit tests | `./gradlew :app:testDebugUnitTest :app:assembleDebug` in GitHub Actions |
| 2026-12-18 | Duplicate review | Possible duplicates are saved at import and listed on a Review tab, sure matches (same bank reference) first. "Same spend" hides the later row from totals without deleting it; "Different" keeps both; every call can be undone. Database moved to version 2 (version 1 held only re-importable the other app data, so it is rebuilt) | `./gradlew :app:testDebugUnitTest :app:assembleDebug` in GitHub Actions |
| 2026-12-18 | Monthly budgets and alerts | Budget per category = median of the last 6 complete months (zero months count), rounded up to the next ₹500; categories with spend in fewer than 3 of 6 months are left out. Smoke run on the real backup (counts only): 19 categories get a budget, 9 with spend in all 6 months. Edits are kept when budgets are recalculated. Alerts at 70/90/100% once each a month, via a twice-daily on-phone check; lock-screen shows only "Budget alert". Database version 3 with a real migration from version 2; schema now exported | `gradle :core:test` (4 planner tests); GitHub Actions build |
| 2026-12-18 | Database layout v3 saved in `app/schemas`; CI now fails if the layout changes without a saved schema | Lets future migrations be checked so updates keep data |
| 2026-12-18 | Report tab: "What went wrong" for any month, against budgets and a typical month (median of the 6 before), with the merchants behind each rise, big one-offs at new merchants and what went well; the current month is compared up to the same date | Don chose the monthly report after budgets |
| 2026-12-18 | Bill reminders | the backup file's BILL/BANK BILL rows turned out to be bill notices (statement amount and due date), not spends; they no longer count in totals, budgets or the report. Bills are grouped by type, bank and last 4 digits; repeat interval is the median gap. Smoke run on the real backup (counts only): 11 recurring bills, 7 of them card bills, 4 unpaid past their date because the other app never recorded a payment. Bills tab with Paid/Undo, edit, stop, and manual bills (monthly, quarterly, yearly). Reminders 5 and 2 days before and on the due day through the twice-daily check. Database version 4 with a migration from 3, checked against Room's schema by a unit test. Not built yet: stopping reminders from a payment SMS | `gradle :core:test` (7 planner tests); GitHub Actions build |
| 2026-12-18 | Tester's check before phone install | Screen tests with made-up data (pictures of every screen, taps on Paid, Add a bill, Same spend, lock), on-emulator tests (database upgrades 2→4 and 3→4 keep data, SQLCipher file is encrypted and reopens, lost key starts empty, app opens every tab, background check runs), Android lint in CI. Fixed: a re-import wiped Don's duplicate calls; import summary mislabelled the other app budget history as bill reminders; background check swallowed cancellation; amounts now use Indian digit grouping (₹1,23,456.50). Result: 62 unit and screen tests pass (3 skipped, need the private backup), 7 of 7 emulator tests pass, lint 0 errors and 23 warnings (outdated libraries, target API, no app icon). Open: CI signs each build with a new debug key, so an update would need an uninstall; debug build is debuggable; release (R8) build never run. The add-bill form is tested on the emulator because Robolectric can't idle with it open | GitHub Actions run 50294722712 |
| 2026-12-18 | Fixed signing key | Builds are signed with one personal key (PKCS12, alias "finance", 30 years) from the repo secrets SIGNING_KEYSTORE_B64 and SIGNING_PASSWORD, so a new build installs over the old one and keeps the data. The key is never committed; without the secrets a build falls back to a throwaway debug key. CI prints the signer certificate | GitHub Actions |

## 2026-12-18 — Import crash on a vivo phone, version 0.1.1, renamed Aagaaru
- Report: app closed when adding the backup file. Reproduced on emulators (API 34/35/36): tapping "Choose backup file" threw
  `IllegalArgumentException: Can only use lower 16 bits for requestCode` from FragmentActivity. biometric 1.1.0 pulled in fragment 1.2,
  which rejects the request codes the modern file picker uses. Fix: fragment-ktx 1.8.5.
- Hardening: picker registered on the activity (any file type, GetContent fallback); time in the picker doesn't start the
  60 s lock (up to 10 min); screen data, duplicate calls and notifications log errors instead of closing the app.
- Crash note: uncaught errors and Android's last exit reason (crash, freeze, system kill) saved without amounts, names or
  account numbers; offered to copy on next start; also "Copy details for Claude" when an import stops.
- New device test: made-up 17,137-record backup (same shape as the real one) through the picker, then every tab scrolled.
  Run 50356022845: API 34, 35, 36 all pass (import ~3 s); 16 KB-page phone (API 35): import passed, budget step timed out
  while Google Play services crashed on the image (not this app); the same test passed fully on that image in run 50352145815.
- Native libraries are 16 KB aligned. App name: Aagaaru (package and signing key unchanged).

## 2026-12-18 — Way of working (Apple design + Google quality, mapped to TPS)
- Jidoka: installable APK now comes only from the `install-build` job, which needs build and device tests to pass.
- Poka-yoke: Kotlin warnings are errors (app and core); lint errors stop the build.
- Kaizen and DORA: docs/RELEASES.md logs each release, problems on Don's phone and time to restore.
