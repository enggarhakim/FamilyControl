# Backend setup

Nothing is deployed. These are the steps for the owner's **development** project. Keep production in a second project. Never paste keys into chat, issues or commits.

## Parts

| Part | Plan | Job |
|---|---|---|
| Firebase Authentication | Spark (free) | Google sign-in for guardians, device identity for child phones |
| Cloud Firestore | Spark (free) | Family data, read directly by the app within `firestore.rules` |
| Cloudflare Worker (`backend/worker`) | Workers Free | Families, invitations, unlink codes, rules, revocation, usage uploads, account deletion |

Free quotas change. Check both price pages before deploying.

## 1. Firebase

1. Create a project, for example `family-guard-dev`, and stay on Spark.
2. Authentication: enable **Google** as the only provider.
3. Firestore: create the `(default)` database in production mode. Choose the region carefully because it cannot be changed. `asia-southeast2` is Jakarta.
4. Add an Android app `id.nggr.familycontrol` with the SHA-1 of the key that signs the APK. Google sign-in fails without it.
5. Deploy the rules and indexes: `cd backend && npx firebase deploy --only firestore --project PROJECT_ID`. Without the indexes the daily cleanup fails.

## 2. Worker

1. In Google Cloud IAM, create a service account for the Worker with only the role **Cloud Datastore User**. Download one JSON key and keep it outside the repository.
2. Set `FIREBASE_PROJECT_ID` in `backend/worker/wrangler.jsonc`.
3. From `backend/`:

```bash
npx wrangler login
npx wrangler secret put SERVICE_ACCOUNT --config worker/wrangler.jsonc   # paste the JSON at the prompt
openssl rand -base64 48 | npx wrangler secret put CODE_SECRET --config worker/wrangler.jsonc
npx wrangler deploy --config worker/wrangler.jsonc
```

4. Delete the downloaded JSON key.

A daily job at 18:17 UTC removes expired codes and counters, and usage and history older than 30 days.

## 3. App

Pass the public client values as Gradle properties, for example in `~/.gradle/gradle.properties`:

```properties
familyGuard.API_URL=https://family-guard-dev.ACCOUNT.workers.dev
familyGuard.FIREBASE_PROJECT_ID=family-guard-dev
familyGuard.FIREBASE_APP_ID=1:000000000000:android:0000000000000000
familyGuard.FIREBASE_API_KEY=...
familyGuard.GOOGLE_WEB_CLIENT_ID=....apps.googleusercontent.com
```

Then run `./gradlew :app:assembleProdDebug`. If one value is missing, the app says that it is not connected and refuses to enroll. These values identify the project and are not secrets; access is limited by the rules and the Worker.

## Still open

- A stable signing key for test builds. CI creates a new debug key per run, so its SHA-1 cannot be registered.
- App Check, before anyone outside the family uses it.
