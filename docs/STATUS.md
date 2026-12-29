# Status

Updated 2026-12-29. **Phase 1 is done. Phase 2 is written and passes its automated tests, but nothing is deployed and nothing has been tested on a physical phone.**

## Verified in GitHub Actions (Ubuntu, JDK 21)

| Command | Result |
|---|---|
| `./gradlew :core:domain:test` | 25 passed |
| `./gradlew :app:testDemoDebugUnitTest` | 9 passed (Robolectric, API 36) |
| `./gradlew :app:testProdDebugUnitTest` | 6 passed, against a local test server |
| `./gradlew :app:lintDemoDebug :app:lintProdDebug` | 0 errors |
| `./gradlew :app:compileProdReleaseKotlin` | Compiles without demo sources |
| `./gradlew :app:assembleDemoDebug` | Demo APK, attached to each CI run |
| `cd backend && npm test` (JDK 25, Node 24) | 24 passed without an emulator, 27 passed in the Firestore emulator |
| `cd backend && npm run build:worker` | Worker bundle builds; not deployed |

## Done

- Phase 1: single APK with role picker, disclosure, both role experiences, secure reset, dark mode, demo states
- Phase 2 server: families, invitations, unlink codes, rules, revocation, rate limits, cleanup, Firestore rules per family
- Phase 2 app: Google sign-in, pairing, linked phones screen with unlink code and revocation, all in the `prod` environment

## Not done or not verified

- Google sign-in with a real account, and any request to a real Firebase or Cloudflare project
- Pairing between two physical phones, TalkBack and large fonts
- `prodRelease` has been compiled, not packaged or run
- Usage access, notifications, screen sharing, assistance
- Account and family deletion
- English translation. All text is already in resources
- Unsaved rule changes are lost when the phone is rotated
- Demo changes are lost when the app closes

## Known problem in the emulator

The Firestore emulator does not answer a REST `GET` for a document when it carries `transaction`. The Worker uses `batchGet`, which works, and every Firestore request now stops after ten seconds.

## Blockers

Firebase and Cloudflare development accounts owned by the owner, a stable signing key for test builds, and approval for the first deployment. See [BACKEND_SETUP.md](BACKEND_SETUP.md).

## Next

1. The owner's steps in [BACKEND_SETUP.md](BACKEND_SETUP.md)
2. Two-phone test from [TESTING.md](TESTING.md)
3. Phase 3 in [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md)
