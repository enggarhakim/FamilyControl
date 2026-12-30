# Decision log

| # | Date | Decision | Reason |
|---|---|---|---|
| 1 | 2026-12-29 | Application ID `id.nggr.familycontrol`, repository `FamilyControl`, app name Family Guard | Owner's instruction. Replaces the provisional `com.familyguard.app` in the specification |
| 2 | 2026-12-29 | Two Gradle modules: `:app` and pure Kotlin `:core:domain` | Rules can be tested without Android. More modules would be empty today |
| 3 | 2026-12-29 | Flavors `demo` and `prod`, never per role | Fake data is compiled only into `demo`, and `demoRelease` is disabled |
| 4 | 2026-12-29 | No permissions or services in Phase 1 | Nothing uses them yet; a test enforces it |
| 5 | 2026-12-29 | Small navigation stack in the domain module instead of a navigation library | Role isolation is a unit-tested pure function. Reconsider if deep links are needed |
| 6 | 2026-12-29 | Explicit dependency container, no Hilt | One application object and two environments do not justify it |
| 7 | 2026-12-29 | Room, WorkManager, Firebase and WebRTC are not added yet | Each arrives with the phase that uses it |
| 8 | 2026-12-29 | Revoke before clearing local data on reset | A phone must not look unlinked while its credential still works |
| 9 | 2026-12-29 | No "offline" label for a child's phone | A delayed sync does not prove that it is disconnected |
| 10 | 2026-12-29 | targetSdk 36, compileSdk 37.1 | 36 is the current Google Play requirement; current AndroidX needs compileSdk 37.1. Move the target to 37 after testing its behaviour changes |
| 11 | 2026-12-29 | AGP 9.5.3, Gradle 9.8.2, Kotlin 2.4.21, Compose BOM 2026.12.00 | Combination already used together by another public project and confirmed by this repository's CI |
| 12 | 2026-12-29 | APK is built by GitHub Actions | The development sandbox cannot reach Google Maven or the Android SDK |
| 13 | 2026-12-29 | Unavailable features are described in text and have no buttons | Controls must not look functional before they are |
| 14 | 2026-12-29 | Apache License 2.0 with a `NOTICE` file | Owner wants free use with attribution to the developer and this repository |
| 15 | 2026-12-29 | Guardians sign in with Google | Owner's choice. No new password to manage |
| 16 | 2026-12-29 | Server functions run on Cloudflare Workers Free instead of Cloud Functions | Owner approved it to avoid the Blaze plan. The security requirements stay the same |
| 17 | 2026-12-29 | Rules for a phone are saved through the Worker | The change and its history entry are written together; clients cannot write history |
| 18 | 2026-12-29 | Approval code and revocation are one server step | A code can no longer be accepted without the access ending |
| 19 | 2026-12-29 | Client configuration comes from Gradle properties, not `google-services.json` | A public repository stays free of project files, and an unconfigured build refuses to enroll |
| 20 | 2026-12-29 | The prod environment requests network access | Needed to reach the server. The demo still requests nothing; both lists are tested |
| 21 | 2026-12-30 | Usage goes through the Worker, not directly to Firestore | Firestore rules cannot check every entry of a list |
| 22 | 2026-12-30 | No Room database. Replaces the plan for Phase 3 | Android keeps usage events for several days, so an offline phone reads them again later. Family data stays off the phone's storage |
| 23 | 2026-12-30 | Time is added up from single events instead of Android's daily totals | Android's intervals do not follow local midnight |
| 24 | 2026-12-30 | Nothing from before the pairing is read. A past day without usage is left out | The child agreed from that moment on, and missing is not zero |
| 25 | 2026-12-30 | Ongoing notification without a foreground service | The sync takes seconds. Android 14 and later allow swiping it away, so every sync shows it again |
| 26 | 2026-12-30 | Launcher `<queries>` instead of `QUERY_ALL_PACKAGES` | Names of apps that can be opened are enough |
| 27 | 2026-12-30 | `prod` requests usage access, notifications, wake lock and start after boot | Needed for reading usage, the visible sign and the regular sync. The demo still requests nothing; both lists are tested |

## Open questions for the owner

1. Which Google account will own the Firebase development project?
