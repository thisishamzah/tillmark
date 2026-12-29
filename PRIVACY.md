# Privacy

Tillmark has no server, no accounts, no advertising and no tracking. Nothing is sent to its maker.

## What can leave the phone

| When | What is sent | To |
|---|---|---|
| If you choose **Online with Claude** under Reading receipts. Off unless you turn it on. | Every photo or PDF you add to an entry, with your own API key | Anthropic, which may keep it for up to 30 days. It also sees your IP address, and charges your own Claude account. |
| If you choose a cloud drive for the automatic backup | One file with all your books and attached files | The drive you chose, sent by that drive's own app |
| If Google backup is on for your phone | Your books and settings, without photos and files | Your own Google backup, sent by Android |
| When you export, share or send a reminder | What you chose to share | The app you picked |

Once something is with another app or company, its privacy rules apply.

Receipts read **On this phone**, the standard choice, are not sent anywhere. That reader is Google's ML Kit, and the parts that would report its usage to Google are removed from the app.

## What to know about your books

- The app lock asks for the phone's fingerprint, face or PIN. It does not encrypt the books.
- A backup file is not encrypted. Anyone who can open it can read your books, so keep it somewhere private.
- An API key is stored encrypted, and is left out of every backup.
- Uninstalling the app deletes its books from the phone.

## Permissions

| Permission | Why |
|---|---|
| Notifications | Due dates, repeating entries and backup problems. Optional; Android 13 and newer ask first. |
| Internet | Only for reading receipts online |
| Fingerprint and face | The app lock. Android does the check, and the app only learns whether it passed. |
| Start after a restart, keep awake, network state, foreground service | Come with the Android library that runs the daily check |

Tillmark does not ask for your contacts, location, storage or camera. Photos are taken with the phone's own camera app, and files are picked with Android's own picker.
