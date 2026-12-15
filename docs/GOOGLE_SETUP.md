# Enabling optional Google Drive backup and sync

EnvelopeX is local-first and works fully without any Google Cloud project. The
first-launch screen always offers **Continue without account**, and the app builds,
installs, and passes its tests with the default blank configuration.

Google sign-in is optional. When enabled, EnvelopeX asks Google for **only** the
`https://www.googleapis.com/auth/drive.appdata` scope and stores a single hidden file,
`envelopex-sync.json`, in the user's own Google Drive App Data folder. There is no
EnvelopeX server and no Firebase project.

Follow the manual steps below once per build/signing key. They take about 10 minutes.

---

## 1. Prerequisites

- The package name is fixed: `com.mani.envelopex`.
- You need the **SHA-1 fingerprint** of the keystore that signs the build you install.

### Debug build SHA-1

```powershell
# Windows (run from any folder; keytool ships with the JDK)
keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android
```

```bash
# macOS / Linux
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
```

Look for the line starting with `SHA1:`. Copy the 20 colon-separated hex pairs.

### Release build SHA-1 (optional, needed for a signed release APK)

```powershell
keytool -list -v -keystore keystore\envelopex-release.jks -alias envelopex
```

Enter the keystore password from your local, git-ignored `keystore.properties`. If
you do not have the release keystore, skip this for now; add it later before
distributing a release build with sync enabled.

---

## 2. Create a Google Cloud project

1. Open the [Google Cloud Console](https://console.cloud.google.com/).
2. Click the project selector at the top → **New Project**.
3. Name it (for example `EnvelopeX`), choose an organisation if required, and click
   **Create**.
4. Make sure the new project is selected in the project selector.

No billing account is required for the Drive API at normal personal usage levels.

## 3. Enable the Google Drive API

1. Go to **APIs & Services → Library**.
2. Search for **Google Drive API**.
3. Open it and click **Enable**.
4. Wait until the API page shows "API enabled".

Only the Drive API is required. Do **not** enable the older Google Sign-In SDK or
Firebase; EnvelopeX uses Credential Manager plus the Google Identity Authorization API
from Google Play services.

## 4. Configure the OAuth consent screen

In the Cloud Console go to **APIs & Services → OAuth consent screen** (newer consoles
call this **Google Auth Platform → Branding / Audience / Data Access**).

1. **Audience / User type:** choose **External** for a personal project (or
   **Internal** if your Google Workspace organisation allows it). Click **Create**.
2. **App information:** enter an app name (for example `EnvelopeX`), a user support
   email, and a developer contact email. Save and continue.
3. **Scopes:** click **Add or remove scopes** and add:
   `https://www.googleapis.com/auth/drive.appdata`

   You can paste that URL into the filter box. This is the only scope EnvelopeX
   requests. It gives access only to the app's own hidden App Data folder, not to the
   rest of the user's Drive.
4. **Test users:** while the publishing status is **Testing**, click **Add users** and
   add every Google account you will use to sign in (including your own test
   accounts). Accounts that are not listed as test users get an "access blocked" /
   `access_denied` error.
5. Save. You can leave the publishing status as **Testing** for personal use. Apps in
   Testing with an External audience have refresh tokens that expire after about
   7 days, so background sync may occasionally ask you to sign in again in the
   foreground. Publish the app (or use an Internal Workspace app) if you need
   long-lived background access.

## 5. Create the Android OAuth client ID

This binds the app's package name and signing certificate to your project.

1. Go to **APIs & Services → Credentials**.
2. Click **Create credentials → OAuth client ID**.
3. Application type: **Android**.
4. Name: `EnvelopeX Android (debug)` (or similar).
5. **Package name:** `com.mani.envelopex` — exactly, all lowercase.
6. **SHA-1 certificate fingerprint:** paste the debug SHA-1 from step 1.
7. Click **Create**.

If you also build a release APK, repeat steps 2–7 with a second Android client:
same package name, and the release keystore's SHA-1. You can have several Android
client IDs in the same project; each one is tied to one signing certificate.

> No Android client secret is needed or embedded in the app. Only the Web client ID
> from the next step goes into the app.

## 6. Create the Web OAuth client ID

Credential Manager's `GetGoogleIdOption` uses a **Web application** client ID as its
`serverClientId` to mint the Google ID token that tells EnvelopeX which account was
chosen.

1. Still in **Credentials**, click **Create credentials → OAuth client ID**.
2. Application type: **Web application**.
3. Name: `EnvelopeX Web (for Credential Manager)`.
4. Authorised JavaScript origins / redirect URIs can be left empty — EnvelopeX does
   not use a browser redirect flow.
5. Click **Create**.
6. Copy the **Client ID** shown (it ends in `.apps.googleusercontent.com`).

## 7. Put the Web client ID in the app

Open `app/src/main/res/values/google_config.xml` and paste the Web client ID between
the tags:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="google_web_client_id" translatable="false">1234567890-abc123def456.apps.googleusercontent.com</string>
</resources>
```

Leave it blank (`<string name="google_web_client_id" translatable="false"></string>`)
to ship a local-only build: the account screen then explains that Google sign-in is
not configured, and **Continue without account** works as usual.

Rebuild and reinstall after changing the value:

```bash
gradlew.bat assembleDebug
gradlew.bat installDebug
```

## 8. Build and test sign-in

1. Install the debug build on a device or emulator that has Google Play services and
   is signed into the Google account you added as a test user.
2. Launch EnvelopeX, tap **Continue with Google**, pick the account, and grant the
   Drive App Data permission on the Google consent screen.
3. EnvelopeX shows a progress screen while it checks Drive, merges, and uploads the
   first `envelopex-sync.json`.
4. Open **Settings → Google account** and confirm the email, **Last synced …**, and
   **Sync now** appear.

### Test two-device sync

1. Device A: sign in, add an envelope or a pending payment. Pending payments use an
   expedited WorkManager upload that is saved to Room before the UPI app opens and
   survives the app being killed.
2. Device B (second phone/emulator, same Google account): install, sign in on the
   first-launch screen, and wait for the restore progress screen to finish.
3. Verify the same envelopes, expenses, transfers, and **pending** expenses appear on
   Device B.
4. Create data on both devices while offline, go online, and confirm both sets of
   records are kept (records are merged by UUID and newest `updatedAt`, never
   silently discarded).
5. Delete a record on one device, sync, then sync the other device and confirm the
   deletion propagates.

### Test a new-device restore

1. On a device with synced data, uninstall EnvelopeX (or clear app storage).
2. Reinstall, tap **Continue with Google**, and sign in with the same account.
3. The progress screen should report checking, merging, and uploading, then the app
   opens with your envelopes, cycles, expenses, transfers, and pending payments.

---

## Troubleshooting

| Symptom | Likely cause | Fix |
| --- | --- | --- |
| "Google sign-in is not set up in this build" | `google_web_client_id` is blank or the APK was not rebuilt after editing it | Paste the Web client ID and rebuild/reinstall. |
| Credential Manager fails immediately or returns `DEVELOPER_ERROR` / API exception 10 | SHA-1 or package name mismatch | Re-check the Android OAuth client's package (`com.mani.envelopex`) and SHA-1 against the keystore that signed the installed APK. Adding a second Android client for release builds is a common miss. |
| Account picker works, but Drive consent fails | Consent screen not configured or account is not a test user while in Testing | Add the account under OAuth consent screen → Test users, or publish the app. |
| `access_denied` / "app is blocked" | Same as above, or the `drive.appdata` scope was not saved on the consent screen | Add the scope and the test user, then try again. |
| "Drive permission was not granted" | Consent activity was cancelled or the Drive API is disabled | Grant the permission on the Google screen; confirm the Google Drive API is enabled in the project. |
| Sync fails with 401/403 | Access token expired or consent revoked | Open Settings → **Sync now** (or sign in again). If the OAuth app is in Testing, refresh tokens may expire weekly. |
| Sync fails with 403 `storageQuotaExceeded` / `insufficientFilePermissions` | Drive account issue or API not enabled for the OAuth project | Check Drive storage and that the same Cloud project owns the OAuth client. |
| Sync fails with HTTP 412 | Another device wrote the file while this one was uploading | EnvelopeX retries the merge automatically (up to 3 attempts). If all attempts fail it keeps local data and WorkManager retries later. |

To reset a test device's Google state, sign out inside **Settings → Google account**,
or clear the app's storage / uninstall and reinstall. Adding your email under
**OAuth consent screen → Test users** is required every time the publishing status is
**Testing**.

## What is stored where

- Room on the phone remains the source of truth. The Drive file is a mergeable backup
  and transport copy; it never stores computed balances, only raw ledger records.
- The Drive file is written to the project's `appDataFolder` space. It is hidden from
  the user's normal Drive UI and from other apps. The developer of EnvelopeX has no
  server and no way to read it.
- EnvelopeX never holds or moves money. UPI payments are still handed to the user's
  installed UPI app.
- The app requests `INTERNET` and `ACCESS_NETWORK_STATE` (in addition to camera and
  biometric permissions) only for optional Drive sync and WorkManager's network
  constraint.

## Security notes

- The OAuth access token lives in memory and is cached for at most 50 minutes. It is
  never written to disk.
- No client secret is shipped in the APK. The Android and Web client IDs are public
  identifiers, not secrets.
- Signing out clears the cached credential state and token and keeps local data on
  the phone. To remove synced data from Drive, delete
  `appDataFolder/envelopex-sync.json` from Google Drive's hidden app data (for example
  via the Drive API) or delete your app's data from your Google Account's third-party
  connections page.
- The app lock stays device-local and is never uploaded by sync.
