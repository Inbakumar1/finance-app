# finance-app

A private, personal Android app that reads bank and card SMS on the phone, sorts spending, tracks bills, compares against budgets and explains what went wrong. Advice only: it never pays bills or moves money.

- Platform: Android, Kotlin, Jetpack Compose
- Storage: on-device only, encrypted (Room on SQLCipher, keys in Android Keystore)
- Status: Phase 0 (data and rules). No app code yet.

## Data rules for this repository

- No real transaction data, SMS text, card numbers, account numbers or exports ever go in this repo.
- Parser tests use masked or made-up samples only, in `test-fixtures/`.
- `.gitignore` blocks common export formats as a second line of defence.

## Logs

- `docs/BUILD_LOG.md`: one entry per phase gate, with the test results that passed it.
- `docs/PARSER_TEST_CASES.md`: one row per bank SMS format.
