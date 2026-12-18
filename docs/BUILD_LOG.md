# Build log

One entry per gate. Each entry lists the date, the gate, the numbers measured and the test run behind them.

| Date | Gate | Result | Evidence |
| --- | --- | --- | --- |
| 2026-12-18 | Phase 0 started | Plan locked; repository created | - |
| 2026-12-18 | Core module: backup importer, duplicate check, reward engine | 16 unit tests pass on synthetic data. Local smoke run on a real backup (file and counts not in repo) | `gradle :core:test`; `BACKUP_CSV=<path> gradle :core:test --tests '*RealBackupSmokeTest*'` |
| 2026-12-18 | Reward rules draft | Card rules from banks' public terms, read 18 Dec 2026 | `core/src/main/resources/rewards/reward-rules-draft-2026-12-18.json` |
| 2026-12-18 | Android app scaffold | First screen, no internet permission, screenshots blocked, cloud backup excluded. Compiled by GitHub Actions only (Google's Android repository is not reachable from the build machine used here) | `.github/workflows/build.yml` |
