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

## Open questions for the owner

1. Which Firebase account will own the development project (Phase 2)?
2. How should guardians sign in: Google, or email and password?
3. Which licence should this public repository use?
