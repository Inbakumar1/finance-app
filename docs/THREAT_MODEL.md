# Aagaaru threat model

A short, plain account of what Aagaaru protects, from whom, and where the limits are. Written for
0.13.0 (second outside audit, Y25). It is reviewed with each release that changes how data is
stored or read.

## What is protected

- The transaction database: amounts, shops, accounts (last 4 digits only), categories, notes.
- Small sealed files: taught SMS wordings, the card list and card rules, renamed shops, accounts.
- Backups written to a folder the user picks.

## How

| Asset | Protection |
| --- | --- |
| Database | SQLCipher (AES-256). Its passphrase is random, stored only wrapped by an AES-256-GCM key inside the Android Keystore, in the no-backup folder. Settings shows whether that key is in StrongBox, secure hardware or software. |
| Sealed files | The same Keystore key (AES-GCM). |
| Backups | AES-256-GCM with a key from the backup password (PBKDF2-HMAC-SHA256, 600,000 rounds). Without the password a backup can't be opened. |
| Network | The app has no INTERNET permission, so it cannot send anything anywhere itself. |
| Screen | Screenshots and the recent-apps preview are blocked by default; amounts can be hidden; the widget hides amounts while the app lock is on. |
| App lock | Fingerprint or phone PIN before the data is shown. |

## Who this protects against

- **Someone who picks up an unlocked phone briefly:** the app lock and hidden amounts.
- **Someone who copies the app's files off the phone** (a cloud or device-transfer backup, a lost
  phone without full-disk encryption broken): the database and sealed files are useless without the
  Keystore key, which never leaves the phone.
- **Someone who gets a backup file:** they need the backup password.
- **A wrong or tampered email file:** entries from it wait for the user's Keep, refunds change a credit
  only when exactly one fits and it isn't salary, and Undo puts back everything a read changed.

## Known limits

1. **The app lock is not tied to the database key** (audit E14). The key opens without the lock so the
   background SMS read and backup can run while the app is closed. Someone with full control of an
   unlocked, rooted phone, or with code running inside the app, could read the data. Tying the key to
   the lock would stop background reading; that choice is Don's.
2. **A rooted or compromised phone** can read anything the app can read. Aagaaru does not try to
   detect rooting.
3. **The email file is not signed.** The writer is a scheduled AI task, and its instructions are not a
   safe place for a signing key. The review step above is the protection instead.
4. **Bank SMS can be faked** by another app with SMS permission or a spoofed sender. Aagaaru gives
   advice only and never moves money, so a fake SMS can mislead a figure but cannot spend.
5. **Backup strength depends on the password.** The app suggests a four-word passphrase and shows a
   strength rating.

## Not in scope

Aagaaru never pays, transfers or signs in to a bank, so payment fraud through the app is not possible.
