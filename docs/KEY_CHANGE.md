# Changing Aagaaru's keys (audit E19)

Aagaaru has three keys. This page says what each one protects, when to change it, and how, so a
change never loses data or stops updates from installing.

## 1. The app signing key

- **Protects:** that an update really comes from this project. Android installs an update over the
  old app, keeping its data, only when both are signed by the same key (or a key the old one vouched for).
- **Kept:** in the repository's secrets and in Don's password manager. Never in the repo itself.
- **Change it when:** the key may have leaked, or before the Play Store (Play App Signing takes over).
- **How:**
  1. Make the new key offline. Keep the old one.
  2. Sign one release with both, using Android's key rotation (APK signature scheme v3):
     `apksigner rotate --out lineage --old-signer --ks old.jks --new-signer --ks new.jks`, then sign
     with `--lineage lineage`. Phones on that release now trust the new key.
  3. Only after that release is installed, sign later releases with the new key alone.
  4. Replace the secrets. Note the new certificate fingerprint in RELEASES.md.
- **Never:** sign with a brand-new key without step 2. The update would refuse to install, and the
  only way forward would be uninstalling, which deletes the data on the phone.

## 2. The database key

- **Protects:** the SQLCipher database and the sealed files (shop names, taught SMS, card list,
  widget figures).
- **Kept:** a random key, wrapped by a Keystore key (alias `finance_db_wrap_v1`) that never leaves the phone.
- **Change it when:** a new phone (happens by itself: restore from a backup makes a new key), or a
  suspected copy of the phone's app data.
- **How (planned for a later version):**
  1. Make a new random key and wrap it with a new Keystore alias (`finance_db_wrap_v2`).
  2. Open the database with the old key and run SQLCipher's `PRAGMA rekey` with the new one, in one step.
  3. Re-seal the small files with the new key.
  4. Only when all of that succeeded, save the new wrapped key and delete the old alias. If any step
     fails, keep the old key: since 0.10.0 Aagaaru never deletes data it can't open, it sets it aside (E1).
- **Test first:** the upgrade check in CI must open a database made by the previous version after the change.

## 3. The backup password

- **Protects:** backup files outside the phone.
- **Kept:** only on the phone (sealed) and in Don's password manager.
- **Change it when:** the password may be known to someone else.
- **How:** Settings > Backup > set a new password. New backups use it; old backup files still need
  the old password, so keep it until those files are deleted.
