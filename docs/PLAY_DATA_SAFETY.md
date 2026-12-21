# Draft answers for Google Play's Data safety form

Draft for the 1.0.0 launch track (L3), written for version 0.11.0. Nothing here has been sent to Google. Check each answer against the form itself when it is filled in, because Google changes the questions.

## Why the answers are mostly "No"

Google counts data as collected only when it is sent off the phone. Data that is "only processed locally on the user's device and not sent off-device" does not have to be declared. Sharing that happens "based on a specific user-initiated action, where the user reasonably expects the data to be shared" is also exempt. Aagaaru has no INTERNET permission, so it cannot send anything itself; every file or text that leaves the phone goes only when the user picks a share target or a folder.

Even an app that collects nothing must still fill in the form and give a privacy policy link.

Source: Play Console Help, "Provide information for Google Play's Data safety section" (support.google.com/googleplay/android-developer/answer/10787469).

## Answers

| Question | Draft answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | No | No network permission; nothing is sent by the app. User-chosen shares (backup, CSV, PDF, daily summary file, Ask my AI text, feedback) are user-initiated and expected. |
| Is all user data encrypted in transit? | Not applicable, nothing is sent | No network. Backups the user saves are encrypted with their password. |
| Do you provide a way for users to request that their data is deleted? | Yes | Settings > Your data > Delete all my data removes everything and the key. Uninstalling does the same. |
| Committed to the Play Families policy? | No, not a children's app | Audience is adults managing money. |
| Independent security review | No | Not done. Could be considered after launch. |

## What the app reads on the phone (for the privacy policy, not the form)

| Data | Used for | Leaves the phone? |
|---|---|---|
| Bank and card SMS | Adding spends, money in, balances, bills | No |
| Files the user picks (backup, CSV, card rules, email file) | Import | No |
| Entries the user types | Spends, budgets, accounts | No |
| Crash note (code location, phone model) | Showing the user why the app closed | Only if the user sends feedback |

## Things to check when filling in the form

- The form asks about each data type (Financial info, Messages, App activity and so on). Each answer stays "not collected" as long as the app has no INTERNET permission and no third-party library sends data. The build fails if INTERNET appears in the merged manifest; the library list in each CI run shows nothing that sends data.
- If any later version adds sync, sign-in, crash upload or ads, these answers must change before that release.
- The privacy policy link must be a public web page. See PRIVACY.md and the checks listed there.
