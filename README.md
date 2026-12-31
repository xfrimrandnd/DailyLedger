# Daily Ledger 0.9.0

All phases are written. The debug APK builds on GitHub Actions. **The screens have not yet been tried on a phone.**
Tests passing: 20 for the rules in `core/`, 5 for the database on an emulator.

## Build
- **Android Studio:** open this folder, wait for sync, press Run with a phone connected.
- **GitHub:** put these files (including `.github`) at the top of a repository. The Actions tab runs the
  tests and provides `daily-ledger-debug-apk`.
- Command line: `./gradlew :core:test :app:assembleDebug` (JDK 17, Android SDK 35).
- Database tests on a phone or emulator: `./gradlew :app:connectedDebugAndroidTest`.

## Layout
| Folder | Contents |
|---|---|
| `core/` | accounting postings, balances, reports, budget rules, money, PIN and backup encryption |
| `app/.../data` | Room schema (14 tables), atomic repository |
| `app/.../io` | backup, PDF, daily reminders |
| `app/.../ui` | Compose screens, view model, theme, charts |

## Behaviour to know
- A credit card purchase is an Expense paid from the card. Card fees and interest are entered the same way.
- Money borrowed "from a bank or card" is tracked as a loan, not as card outstanding.
- Opening balances are dated the day they are first entered.
- The dashboard account filter narrows income, expense, charts and recent entries, not total balances.
- Reminders are checked about once a day, so they are not exact-time alarms.
- Attached files are not copied into backups. The PIN does not encrypt the database.
- Charts are drawn with Compose Canvas, without a chart library.

## Not done
- Testing on a real phone and performance tuning.
- Signed release APK (needs your own signing key).

## Rules for changes
Money is `Long` minor units. Record money only through `Postings`. Schema changes need a Room
`Migration`; never a destructive one.
