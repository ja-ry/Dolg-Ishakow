# DOLG — Android app

Kotlin + Jetpack Compose + Material 3, Firebase Authentication (Email/Password), Cloud Firestore.

## Firebase setup (required before first build/run)

1. Create a Firebase project and register Android app with package `com.dolg.app`.
2. Download `google-services.json` and place it in `app/google-services.json` (do not commit this file publicly).
3. In Firebase Console → Authentication → Sign-in method, enable **Email/Password**.
4. Create exactly four user accounts in Authentication:
   - one account for Кристина
   - one account for Ярик
   - one account for Настя
   - one account for Богдан
5. Copy each account's UID. In Firestore create `members/{UID}` with fields:
   - `name`: exact display name (Кристина / Ярик / Настя / Богдан)
   - `email`: account email
   Only provision these four documents from the Firebase Console or trusted Admin SDK. The app does not expose public registration.
6. Create Firestore database and publish `firestore.rules` from this repository.
7. For GitHub Actions, add repository secret `GOOGLE_SERVICES_JSON` containing the complete contents of `google-services.json`.

## Build

Open the folder in Android Studio (JDK 17, Android SDK 35), sync Gradle, then run `assembleDebug`.

APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Current implementation scope

Included: Firebase email/password sign-in, four-name identity check against admin-provisioned member records, real-time Firestore operation/chat listeners, append-only financial records, daily gross/tax/net/share/payout calculations, basic debt settlement suggestion, employee summary, operation history, and GitHub Actions debug APK workflow.

Before production use, complete the remaining acceptance items: transactional settlement/transfer flows, robust date picker and date validation, unread counters and push notifications (FCM), per-person all-time profile ledger, timezone-safe server timestamps, admin provisioning tooling, emulator/unit/integration tests, and production release signing. The current debt view is a deterministic net-settlement suggestion from each employee's daily share minus payouts; it is not a full pairwise debt ledger. Tax rounding is to the nearest kopeck and each employee share currently uses integer division; remainder handling should be explicitly agreed before real money is reconciled.
