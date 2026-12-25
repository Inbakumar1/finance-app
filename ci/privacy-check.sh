#!/usr/bin/env bash
# Privacy check (0.14.0), run by CI on every push and by the pre-commit hook (ci/install-hooks.sh).
# The repo is public, so it must hold none of Don's personal or money details. It fails on:
#   - an email address, other than example.com and the commit bot's no-reply address
#   - a 16-digit card number outside tests (tests use well-known dummy numbers)
#   - a 10-digit mobile number outside tests, other than banks' public help numbers listed below
#   - the old app's name, or Don's family name outside the app's package id and the repo's own address
# It checks tracked text files, or the files given on the command line.
set -u
cd "$(git rev-parse --show-toplevel)"
if [ $# -gt 0 ]; then files=("$@"); else mapfile -t files < <(git ls-files); fi
# Banks' public help and SMS numbers, printed on their own messages and websites.
# 1.1.0: 9594612612 and 9223766666 are banks' public balance numbers (see core BalanceLines), not personal numbers.
allowed_numbers='7308080808|9215676766|9876543210|9999999999|9594612612|9223766666'
fail=0
report() { echo "PRIVACY_CHECK: $1"; fail=1; }
for f in "${files[@]}"; do
  [ -f "$f" ] || continue
  case "$f" in *.png|*.jpg|*.jpeg|*.webp|*.jar|*.ttf|*.otf|*.ico|*.p12|*.keystore|*.zip|*.gz) continue ;; esac
  grep -Iq . "$f" 2>/dev/null || continue
  test_file=0
  case "$f" in */src/test/*|*/src/androidTest/*|test-fixtures/*) test_file=1 ;; esac
  while IFS= read -r hit; do
    case "$hit" in *@example.com*|*noreply@anthropic.com*|*@users.noreply.github.com*) continue ;; esac
    report "$f: email address"
  done < <(grep -noIE '[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}' "$f" 2>/dev/null)
  if [ $test_file -eq 0 ]; then
    grep -nIE '\b[0-9]{4}[ -]?[0-9]{4}[ -]?[0-9]{4}[ -]?[0-9]{4}\b' "$f" 2>/dev/null | grep -vE '4111[ -]?1111[ -]?1111[ -]?1111' \
      | while IFS= read -r l; do echo "PRIVACY_CHECK: $f: card-like number on line ${l%%:*}"; done | grep . && fail=1
    grep -noIE '\b[6-9][0-9]{9}\b' "$f" 2>/dev/null | grep -vE ":($allowed_numbers)$" \
      | while IFS= read -r l; do echo "PRIVACY_CHECK: $f: phone-like number on line ${l%%:*}"; done | grep . && fail=1
  fi
  if [ "$f" != "ci/privacy-check.sh" ]; then
    grep -nIi 'finart' "$f" > /dev/null 2>&1 && report "$f: the old app's name"
    grep -nIi 'inbakumar' "$f" 2>/dev/null | grep -viE 'com[./]inbakumar|Inbakumar1/finance-app' | grep -q . && report "$f: family name outside the package id"
  fi
done
if [ $fail -ne 0 ]; then echo "PRIVACY_CHECK failed: take the details above out before committing."; exit 1; fi
echo "PRIVACY_CHECK passed (${#files[@]} files)"
