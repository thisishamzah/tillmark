# Tillmark

A native Android cash book: record cash in and cash out, keep one book per shop or job, and always see the balance. A ledger tracks what each person owes, entry by entry, and a separate book tracks your own spending against monthly limits.

Paid and unpaid are worked out from the entries, never stored: each payment clears the oldest unpaid entries first (`core/.../Debts.kt`).

Kotlin, Jetpack Compose and Room. No account and no server.

Once a day WorkManager adds repeating entries, raises due dates and updates the automatic backup, a single file in a place the person chose. The app lock asks for the phone's own fingerprint or PIN and does not encrypt the books.

Receipts are read on the phone with ML Kit. In Settings a person can switch to reading them with Claude instead, which sends each receipt to Anthropic and uses an API key they enter themselves. That is the only time the app itself uses the network. A cloud backup is sent by the drive app the person chose. Never ship a key inside the app, because anyone can take it out of the APK.

- `core/`: money, balances, filters and the Excel writer. Plain Kotlin with unit tests.
- `app/`: storage, screens, PDF reports, receipts and backup.

## Build

Open the folder in Android Studio and press Run, or with the Android SDK installed:

    ./gradlew :core:test :app:assembleDebug

The APK is written to `app/build/outputs/apk/debug/`.

The signing key is not in this repository. Copy it to `app/debug.keystore` to build an update for a phone that already has the app. Without it the build still works, but that phone must uninstall the app first, which deletes its books.
