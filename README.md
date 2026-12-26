# Budget Tracker (Android / Kotlin)

An offline-first, ad-free Android budget tracker written in **Kotlin + Jetpack Compose (Material 3)** with **Indian Rupee (₹)** formatting, local Room storage, and safe **Google Drive `appDataFolder` backup & merge sync**.

## Features

1. **Quick Add:** Amount (`₹`) with quick presets (`₹50`–`₹1,000`), categories (`Food`, `Travel`, `Bills`, `Shopping`, `Health`, `Other`), optional note, and date (defaults to today).
2. **Today Screen:** Today's total spend hero card, large Quick Add button, and today's expense list with Edit and Delete (with Undo snackbar).
3. **Monthly Budget:** Spent, remaining, and safe daily spend, with visual alerts at **80%** and **100%+**.
4. **Reports:** Month switcher, monthly totals, daily spending bar chart, last 6 months income vs. expenses bar chart, and category donut chart.
5. **History:** Search by note, category, or amount, plus filters for type (`All`/`Expenses`/`Income`), date range, and category.
6. **Income & Savings:** Track monthly income (`Salary`, `Freelance`, `Gift`, `Investment`, `Other`), net savings, and savings rate.
7. **CSV Export & Import:** RFC 4180 CSV export and import via Android Storage Access Framework (zero storage permissions needed).
8. **Optional 9 PM Reminder:** Daily reminder using WorkManager. Requests `POST_NOTIFICATIONS` on Android 13+ only when you enable it.
9. **Google Sign-In & Safe Drive Backup:**
   - Offline-first: all writes go straight to local Room DB first.
   - Automatic background sync via WorkManager when internet is available.
   - Uses **only** the `https://www.googleapis.com/auth/drive.appdata` scope (hidden app data folder).
   - **Back up now** and **Restore** buttons with last backup time and sync status.
   - Never overwrites a newer backup with older or empty data: merges records by UUID with `updatedAt` timestamps and deletion tombstones.

## Permissions

Only the minimum permissions needed:
- `INTERNET` & `ACCESS_NETWORK_STATE` — Google Sign-In and Drive backup.
- `POST_NOTIFICATIONS` — optional, requested only if you turn on the 9 PM reminder.

No ads, no analytics, no storage/camera/location/contacts permissions.

## Google Cloud Setup (Required for Google Sign-In & Drive Backup)

Use the **same signing key** for every build so the SHA-1 never changes.

- **Package name:** `com.lettokke.budgettracker`
- **Scope used:** `https://www.googleapis.com/auth/drive.appdata`

1. Go to [Google Cloud Console](https://console.cloud.google.com/) and create a project (e.g. `Budget Tracker`).
2. Navigate to **APIs & Services → Library**, search for **Google Drive API**, and click **Enable**.
3. Go to **APIs & Services → OAuth consent screen**:
   - Choose **External** → click **Create**.
   - Fill in App name (`Budget Tracker`), User support email, and Developer contact email.
   - Under **Scopes**, add `.../auth/drive.appdata`.
   - Under **Test users**, add your Google email address.
   - Save and finish.
4. Go to **APIs & Services → Credentials → Create Credentials → OAuth client ID**:
   - Application type: **Android**.
   - Package name: `com.lettokke.budgettracker`.
   - SHA-1 certificate fingerprint: paste the SHA-1 of your release keystore (`keytool -list -v -keystore your.jks -alias budget_tracker`).
   - Click **Create**.

## GitHub Secrets Setup (for Signed CI Builds)

In your repository: **Settings → Secrets and variables → Actions → New repository secret**:

| Secret Name | Value |
|---|---|
| `KEYSTORE_BASE64` | Base64 string of your `.jks` file (`base64 -w 0 budget-tracker-release.jks`) |
| `KEYSTORE_PASSWORD` | Keystore store password |
| `KEY_ALIAS` | `budget_tracker` |
| `KEY_PASSWORD` | Key password |

### Automatic Releases
Push a version tag to trigger a signed build and automatically create a GitHub Release with the APK attached:

```bash
git tag v1.0
git push origin v1.0
```

## Build Locally

1. Clone this repository.
2. Create `local.properties` (gitignored):
   ```properties
   sdk.dir=/path/to/android-sdk
   ```
3. To build a **signed release APK**, create `keystore.properties` (gitignored) or pass env vars:
   ```properties
   storeFile=/secure/path/budget-tracker-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=budget_tracker
   keyPassword=YOUR_KEY_PASSWORD
   ```
4. Run unit tests and build:
   ```bash
   ./gradlew testDebugUnitTest assembleRelease
   ```
   Output APK: `app/build/outputs/apk/release/app-release.apk`

## Install on Android

1. Download the signed `.apk` from GitHub Releases (or build locally).
2. Transfer/open the `.apk` on your phone.
3. If prompted, allow your browser/file manager to **Install unknown apps**.
4. Tap **Install**, then **Open**.

## Two-Phone Restore & Sync Test

1. **Phone A:** Install the APK, open **Settings → Sign in with Google**.
2. Add 3 expenses (e.g. Food ₹200, Travel ₹150, Bills ₹500), set a Monthly Budget (e.g. ₹10,000), and tap **Back up now**. Confirm **Last backup** updates.
3. **Phone B:** Install the **same signed APK**, open **Settings → Sign in with Google** with the same Google account.
4. It automatically checks and restores the backup (or tap **Restore**). Confirm all 3 expenses **and** the ₹10,000 monthly budget appear.
5. **Delete propagation test:** On Phone A, delete one expense and tap **Back up now**. On Phone B, tap **Restore** — the deleted expense disappears instead of returning!
6. **Offline empty-guard test:** Clear app data on Phone B, disable Wi-Fi/mobile data briefly, reconnect, sign in — Phone B restores Phone A's data without overwriting it with empty data.
