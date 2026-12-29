# Tillmark

A cash book for Android. Record cash in and cash out, keep one book per shop or job, and always see the balance, who owes you and what you owe. No account and no server. Needs Android 9 or newer.

<img src="docs/book.png" width="300" alt="A book called Corner shop: the balance on top, entries by day with a running balance, and Cash in and Cash out buttons">

## Download

**[Download Tillmark for Android](https://github.com/thisishamzah/tillmark/releases)**: open the newest release and tap the `.apk` file under Assets.

1. Open the file on your phone, and allow your browser to install apps when Android asks.
2. Open Tillmark, make a book and add your first entry.
3. Recommended: open Settings and choose a place for the **automatic backup**, such as Google Drive. Your books are kept on the phone, so without a backup they can be lost with it.

This is an early version, so expect problems. Updates install over the old version and keep your books, but save a backup first. Don't uninstall to update: that deletes them.

## What it does

- **Books** for each shop, job or project, with a running balance, search, and filters for date, person, category and payment mode
- **Ledger**: one account per person, showing who owes whom, what is paid, unpaid or overdue, with due dates and reminders you can send
- **My spending**: your own costs apart from the business, with a monthly limit overall and per category
- **Overview**: totals, trends and where the money went, this month against the last
- **Receipts**: attach several photos or PDFs to an entry; the app reads their totals and adds them up for you to check
- **Calculator** in the amount field
- **Repeating entries** every week, month or year, such as rent or wages
- **Payments matched to an invoice**, or left to clear the oldest unpaid entries first
- **Alerts** the day before money is due, on the day, and a week later if it is still unpaid
- **Export** to PDF, Excel, CSV or a text message, and share it on WhatsApp or in another app
- **App lock** with the phone's own fingerprint, face or PIN
- **Backup** by hand, or automatically once a day to one file in a place you choose
- **Any currency**, or your own symbol, with grouping such as 1,234,567 or 12,34,567
- **Light and dark**, following the phone

## Screenshots

The names and amounts are made up.

| Who owes what | One person's account | Your own spending |
|---|---|---|
| <img src="docs/ledger.png" width="250" alt="The Ledger tab: four people, with what each owes, one of them overdue"> | <img src="docs/person.png" width="250" alt="Maya Catering owes $225.00: each entry is marked paid, unpaid or overdue, with Settle up and Send reminder buttons"> | <img src="docs/spending.png" width="250" alt="The My spending tab: spending this month against a limit, with a bar for each category"> |

| Totals and trends | Add up receipts | Work out an amount |
|---|---|---|
| <img src="docs/overview.png" width="250" alt="The overview: net this month, what changed since last month, and a chart of six months"> | <img src="docs/receipts.png" width="250" alt="Two receipts read as $42.50 and $8.25, added up to $50.75, with a Fill in button"> | <img src="docs/calculator.png" width="250" alt="A calculator keypad under the amount field, showing 213.75+50 = $263.75"> |

| Export or share |
|---|
| <img src="docs/export.png" width="250" alt="Export as PDF, Excel, CSV or text, then send on WhatsApp, share with another app or save to the phone"> |

## Privacy

There is no server, no advertising and no tracking. Receipts are read on the phone unless you choose to have them read online with Claude. The app lock keeps people out of the app but does not encrypt your books, and a backup is a readable file. [PRIVACY.md](PRIVACY.md) lists what can leave the phone and every permission.

## Building

Open the folder in Android Studio and press Run. Or, with JDK 17 or newer and the Android SDK:

```
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

### Signing

The signing key is not in this repository. Without it the build uses your computer's own Android test key. That works, but the result can't install over a copy from the releases page: Android asks you to uninstall that one first, which deletes its books. The maintainer keeps the key at `app/debug.keystore`, which git ignores.

## Tests

```
./gradlew :core:test :app:testDebugUnitTest
```

`core` has plain logic tests. The tests in `app` open the screens on a computer with Robolectric, use them, and save the pictures shown above in `app/build/screenshots/`. They are no replacement for trying the app on a phone.

## Code

Kotlin, Jetpack Compose and Room. `core/` is plain Kotlin without Android, and `app/` is everything else.

| File | What it does |
|---|---|
| `core/Ledger.kt`, `Money.kt` | Books, entries, balances and filters; amounts as whole cents |
| `core/Debts.kt`, `DueAlerts.kt` | What is paid and unpaid, worked out from the entries and never stored; which due dates to raise today |
| `core/Overview.kt`, `Spending.kt` | Totals and trends; monthly limits |
| `core/Repeats.kt`, `Calculator.kt` | Repeating entries; sums typed in the amount field |
| `core/ReceiptParser.kt` | Finds the total, date and shop in the text of a receipt |
| `core/Xlsx.kt`, `TextExports.kt` | Excel, CSV and text exports |
| `app/data/Database.kt`, `LedgerRepository.kt` | Storage |
| `app/data/Backup.kt`, `AutoBackup.kt` | The backup file, and keeping it up to date |
| `app/data/TextReader.kt`, `ClaudeReader.kt` | Reading receipts on the phone, and online |
| `app/data/ApiKeyStore.kt` | The person's own API key, encrypted |
| `app/daily/` | The daily check: repeating entries, alerts and backup |
| `app/export/Reports.kt` | PDF reports |
| `app/AppLock.kt` | The app lock |
| `app/ui/` | The screens |

Never put an API key inside the app: anyone can take it out of the APK.

## Status

A personal project, written largely with AI. These parts pass their automated tests but have not been confirmed on a real phone yet: the app lock, due date alerts, automatic backup to a cloud drive, and reading receipts. It is in English only, and books can't be shared between people or phones. Bug reports are welcome.

## Licence

Tillmark is free software under the [GNU General Public License, version 3](LICENSE). You may use, study, share and change it; if you distribute a changed version, its source must be available under the same licence. It comes without any warranty.

The app also contains Google's ML Kit, which is not free software. [THIRD_PARTY.md](THIRD_PARTY.md) lists everything Tillmark uses from others, and what that means if you want to pass on your own build.

Tillmark is not affiliated with Google, WhatsApp, Anthropic or any other company whose app or service it can use.
