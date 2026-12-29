# Implementation plan

A phase starts only when the gate before it has passed.

| Phase | Scope | Gate |
|---|---|---|
| 1. Foundation and demo | One APK, role picker, onboarding, both role experiences, tests | APK builds; role persistence, guards and reset tested; demo works without credentials |
| 2. Identity and pairing | Google sign-in, Worker-issued invitations, device credentials, Firestore rules | Pairing works; cross-family access, replay and expired codes fail in emulator tests |
| 3. Usage and sync | Usage access onboarding, `UsageStatsManager`, Room, WorkManager, retention, deletion | Real permitted data; denial, revocation and offline handled; monitoring notification visible |
| 4. Live View | Request, acceptance, MediaProjection consent, foreground service, WebRTC, stop | Two-phone proof that nothing is captured before approval and no frame is stored |
| 5. Rules and managed devices | Reminders, capability checks, optional device policies | Stale and unauthorized commands fail; emergency calls always work |
| 6. Attended assistance | Help requests, guidance cards, local camera actions | Nothing starts without local acceptance; either side can stop |
| 7. Release | OEM tests, battery, policy review, signing | Owner approval |

## Phase 2, tasks

- [x] Worker with families, invitations, unlink codes, rules, revocation and rate limits
- [x] Firestore rules per path with cross-family, role escalation and revoked phone tests
- [x] `BackendServices` in `app/src/prod`
- [ ] Owner creates the Firebase and Cloudflare development accounts ([BACKEND_SETUP.md](BACKEND_SETUP.md))
- [ ] Stable signing key for test builds, needed by Google sign-in
- [ ] First deployment and pairing on two physical phones

## P0 acceptance checklist

- [x] The same APK offers both roles
- [x] Choosing a role opens nothing without enrollment
- [x] A child session cannot open parent screens
- [x] Role change needs a secure reset
- [x] Missing data is shown as missing
- [ ] Guardian identity verified by a server (tested with generated keys, not yet with a real Google account)
- [x] Cross-family access rejected by a server (emulator)
- [x] Used and expired invitations rejected by a server (emulator)
- [ ] Real usage summary with the child's permission
- [ ] Account and data deletion
