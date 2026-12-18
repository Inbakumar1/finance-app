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
