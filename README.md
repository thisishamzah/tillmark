# Tillmark

A native Android cash book: record cash in and cash out, keep one book per shop, job or customer, and always see the balance.

Kotlin, Jetpack Compose and Room. No account, no server and no network permission.

- `core/`: money, balances, filters and the Excel writer. Plain Kotlin with unit tests.
- `app/`: storage, screens, PDF reports, receipts and backup.

## Build

Open the folder in Android Studio and press Run, or with the Android SDK installed:

    ./gradlew :core:test :app:assembleDebug

The APK is written to `app/build/outputs/apk/debug/`.
