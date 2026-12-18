# Aagaaru release log

One row per build Don can install. Small numbered releases with a short note (kaizen).
Two numbers come from this log (Google's DORA measures):
- **Change failure rate** = releases that caused a problem on Don's phone ÷ all releases.
- **Time to restore** = from Don's report to an installable fix.

| Version | Date (IST) | CI run | What changed | Problem on Don's phone? | Fixed in | Time to restore |
| --- | --- | --- | --- | --- | --- | --- |
| 0.1.0 | 18 Dec 2026 | 50301410236 | First install: import, lock, duplicates, budgets, report, bills; fixed signing key | Yes: closed on "Choose backup file" (vivo phone, reported 22:45) | 0.1.1 | about 1 hour (installable at 23:44) |
| 0.1.1 | 18 Dec 2026 | 50356022845 | Picker crash fixed (fragment 1.8.5); crash report; renamed Aagaaru; full-size import test on Android 14, 15, 16 | Not yet known | | |

**So far:** 2 releases, 1 caused a problem (change failure rate 50%), time to restore about 1 hour.

## Rules for every release
1. Every check passes before the build can be installed (jidoka): unit and screen tests, lint, device tests on Android 14, 15 and 16. The installable file only appears after all of them pass.
2. Any crash on Don's phone leaves a report he can copy from the app (andon).
3. Compiler warnings and lint errors stop the build (poka-yoke).
4. A crash Don reports first becomes a test that fails, then gets fixed.
