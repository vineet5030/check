# Work & Pay Log

An Android app that logs your work days, hours and pay with one tap, and keeps a monthly note up to date in a folder on your phone. Android 8 or newer. It needs no account, no internet and no storage permission.

## Install it on your phone

**Over USB:** connect the phone, unlock it, then double-click `Install on phone.cmd` on your PC. If the phone asks "Allow USB debugging?", tap Allow. If it asks to confirm the install, tap Install.

**Without USB debugging:** copy `WorkPayLog.apk` to the phone, tap it in the Files app, and allow installs from that app when asked.

## First use

1. Enter your job name, pay per day, currency and standard hours, then tap **Start logging**.
2. Tap **Choose location**. Android's folder picker opens at Documents. Tap **Use this folder**, then **Allow**. You do this once.
3. Tap **Log full day**. You get a notification when the day is saved and the note is updated.

## Seeing the notes in a notes app

The app writes one note a month, such as `2027-01 January.md`, into **Documents / Work & Payment Log**.

1. Install **Obsidian** (free) from Google Play.
2. Choose to open an existing folder as a vault, and pick **Documents / Work & Payment Log**.
3. Your monthly note is there, and it changes each time you log a day.

You can write your own text below the last line of the note (the "work-log:end" marker, visible while editing). The app rewrites only its own part.

### Why not the phone's built-in Notes app?

| Option | New folder | Updates the same note | Works without tapping |
|---|---|---|---|
| **Synced folder + Obsidian (used here)** | Yes | Yes | Yes |
| Share to OPPO Notes or Keep (**Send a copy** button) | No | No, a new copy each time | No |
| Writing directly into OPPO Notes or Keep | Not open to other apps | Not open to other apps | Not open to other apps |

## How pay is filled in

| Status | Counts as | Payment |
|---|---|---|
| Full day | 1 day | Day rate |
| Half day | 0.5 day | Half the day rate |
| Overtime | 1 day | Day rate + extra hours x (day rate / standard hours) x overtime rate |
| Off | 0 days | 0 |

You can change the payment for any single day. Changing a job's day rate affects only days you log afterwards. A shift that ends at or before its start time is counted as ending the next day.

## Screen flow

```
First launch -> Set up your job -> Today
Today    -> one-tap log | Day form | connect, open or share the note
Records  -> Calendar (month) or List (week, month, custom dates) -> Day form (edit, delete)
Settings -> Jobs (add, edit, delete) | Notes folder (rename, move, rewrite) | Confirmations
```

## Database (Room)

| Table | Columns |
|---|---|
| `profiles` | id, name, currency, dayRateMinor, standardMinutes, overtimePercent |
| `entries` | id, profileId, date, status, startMinute, endMinute, breakMinutes, workedMinutes, payMinor, payOverridden, note |
| `month_sync` | month, dirty, revision |

- `entries` has a unique index on (profileId, date), so a day is never counted twice. Deleting a job deletes its entries.
- Money is stored in paise or cents and time in minutes, so totals are exact.
- `month_sync` marks a note as out of date in the same transaction as the entry. If writing the note fails, the app tries again the next time you open it.

## Code map (`app/src/main/java/com/workpaylog/app`)

| Folder | What it does |
|---|---|
| `domain` | Pay, hours, dates and note text. No Android code, covered by unit tests |
| `data` | Room database, settings, and the repository every change goes through |
| `notes` | Writing to the notes folder, and the confirmation notification |
| `ui` | Compose screens and their view models |

## Build it yourself

1. Install Android Studio and open this folder. Let Gradle sync. If Studio offers to upgrade the Android Gradle Plugin, you can decline.
2. Connect the phone with USB debugging on, and press Run.

From a terminal: `gradlew testDebugUnitTest assembleRelease`. The APK is written to `app/build/outputs/apk/release/`.

Every push to GitHub builds the app and runs the full test on emulators for Android 8 and 10 to 17. Results go to the `ci-results` and `ci-android-*` branches.

**Keep `keystore/personal.keystore`.** An update installs over the old app, with your records kept, only if it is signed with the same key. The file is not on GitHub. Make a new private key before publishing on Google Play.
