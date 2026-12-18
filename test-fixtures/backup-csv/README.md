# The other app fixtures

`synthetic-backup.csv` is made up by hand to match the layout of a the other app "fmt2" export
(semicolon separated, quoted, 53 columns, multi-line notes). No row comes from a real export:
banks are TESTBANK, merchants are invented and card numbers are obviously fake.

Never put a real backup export in this repo. `.gitignore` blocks `*.csv` outside `test-fixtures/`.
