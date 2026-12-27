# Tillmark

A native Android cash book: record cash in and cash out, keep one book per shop, job or customer, and always see the balance.

Kotlin, Jetpack Compose and Room. No account and no server.

Receipts are read on the phone with ML Kit. In Settings a person can switch to reading them with Claude instead, which sends each receipt to Anthropic and uses an API key they enter themselves. That is the only time the app uses the network. Never ship a key inside the app, because anyone can take it out of the APK.

- `core/`: money, balances, filters and the Excel writer. Plain Kotlin with unit tests.
- `app/`: storage, screens, PDF reports, receipts and backup.

## Build

Open the folder in Android Studio and press Run, or with the Android SDK installed:

    ./gradlew :core:test :app:assembleDebug

The APK is written to `app/build/outputs/apk/debug/`.
