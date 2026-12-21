# Draft for Google Play's SMS permission declaration

Draft for the 1.0.0 launch track (L4), written for version 0.11.0. Nothing here has been sent to Google.

## What Google allows

Google Play limits READ_SMS and RECEIVE_SMS to the default SMS app, with exceptions. One exception is "SMS-based money management", with "apps that track and manage budget" as the example. Google "may provide a temporary exception" only when there is "currently no alternative method" for the core feature, and it is "Subject to Google Play review and approval". Such apps "may not exfiltrate or share non-financial or personal SMS history". The app must also meet the Prominent Disclosure and Consent rules of the User Data policy.

Source: Play Console Help, "Use of SMS or Call Log permission groups" (support.google.com/googleplay/android-developer/answer/10208820).

This is the biggest risk to a Play launch: approval is Google's call and can be withdrawn later. The app must keep working without SMS (typed entries, backup import, email file), which it already does.

## Draft answers

**Permissions requested:** READ_SMS, RECEIVE_SMS. Not requested: SEND_SMS, RECEIVE_MMS, RECEIVE_WAP_PUSH, call log.

**Core functionality:** Aagaaru is a personal money manager. It reads bank and card transaction SMS on the phone to record spends, money in, account balances and bill dues automatically, so the user doesn't type each one. This is the app's main feature and the reason most people use such an app.

**Why there is no alternative:** In India, banks send transaction alerts by SMS. Banks don't offer an API that a personal app can call on its own, and Aagaaru has no internet permission, so it cannot use bank or account aggregator services.

**How SMS data is handled:**

- Only messages from banks and card companies about money are used. One-time passwords, offers and personal messages are skipped and not stored.
- Card and account numbers are kept as the last 4 digits only.
- Data stays in an encrypted database on the phone. The app has no INTERNET permission, so no SMS content can leave the phone.
- For a bank message the app can't read, a copy is kept with long numbers masked, so the user can teach it or dismiss it.
- The user can turn SMS reading off in Android settings and delete all data in the app.

**Prominent disclosure:** Before Android's permission dialog, the app shows its own screen (0.11.0, in English and Tamil) that says what it reads, how it is used, where it is kept, that it is shared with no one, and how to turn it off. The user taps Allow or Not now. Not now keeps the app usable.

## Demo video plan

Google usually asks for a short video. Plan, to be recorded on a test phone with made-up data only, never a personal phone or real messages:

1. Fresh install, open the app, finish the welcome.
2. Tap to turn on bank SMS: show the disclosure screen in full, then Android's dialog.
3. Send a made-up bank SMS to the test phone (from a second test phone or the emulator's SMS tool).
4. Show the spend appearing in Spends with its category.
5. Show a non-bank message being ignored.
6. Show Settings > Your data > Delete all my data.

Length about 60 to 90 seconds, no voice needed, captions in English.

## Before this can be sent

- The package name must change first (L9), because a declaration is tied to the app listing.
- A public privacy policy page is needed (see PRIVACY.md).
- A closed test with testers comes before production.
