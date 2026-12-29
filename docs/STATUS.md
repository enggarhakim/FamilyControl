# Status

Updated 2026-12-29. **Phase 1 is built and passes its automated gate. It has not been tested on a physical phone.**

## Verified in GitHub Actions (Ubuntu, JDK 21)

| Command | Result |
|---|---|
| `./gradlew :core:domain:test` | 25 passed |
| `./gradlew :app:testDemoDebugUnitTest` | 8 passed (Robolectric, API 36) |
| `./gradlew :app:lintDemoDebug` | 0 errors, 10 warnings |
| `./gradlew :app:compileProdReleaseKotlin` | Compiles without demo sources |
| `./gradlew :app:assembleDemoDebug` | `app/build/outputs/apk/demo/debug/app-demo-debug.apk`, about 13 MB |
| `cd backend && npm test` (JDK 25, Node 24) | 4 passed |

Lint warnings: six about newer versions or target API 37, four suggesting plurals. Indonesian nouns do not change with number, so those four need no action.

The first CI run showed the backend job as green although its tests had not started: the emulator needs Java 25 and `| tee` hid the error. Both are fixed and the passing result above is from the corrected job.

## Done

Single APK with role picker, disclosure, demo enrollment, parent screens (home, activity, rules, settings, pairing, privacy, history), child screens (home, rules, privacy, history), secure reset, dark mode, side rail on wide screens, six demo states, deny-all Firestore rules, CI.

## Not done or not verified

- Installation and behaviour on real phones, TalkBack and large fonts
- Everything that needs a server: real accounts, pairing between phones, sync
- Usage access, notifications, screen sharing, assistance
- English translation. All text is already in resources
- Unsaved rule changes are lost when the phone is rotated
- Demo changes are lost when the app closes

## Blockers for Phase 2

A Firebase development project owned by the owner, and answers to the open questions in [DECISIONS.md](DECISIONS.md).

## Next

1. Manual two-phone check from [TESTING.md](TESTING.md)
2. Phase 2 tasks in [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md)
