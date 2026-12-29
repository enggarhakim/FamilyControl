# Implementation plan

A phase starts only when the gate before it has passed.

| Phase | Scope | Gate |
|---|---|---|
| 1. Foundation and demo | One APK, role picker, onboarding, both role experiences, tests | APK builds; role persistence, guards and reset tested; demo works without credentials |
| 2. Identity and pairing | Firebase Auth, server-issued invitations, device credentials, Firestore rules | Pairing works; cross-family access, replay and expired codes fail in emulator tests |
| 3. Usage and sync | Usage access onboarding, `UsageStatsManager`, Room, WorkManager, retention, deletion | Real permitted data; denial, revocation and offline handled; monitoring notification visible |
| 4. Live View | Request, acceptance, MediaProjection consent, foreground service, WebRTC, stop | Two-phone proof that nothing is captured before approval and no frame is stored |
| 5. Rules and managed devices | Reminders, capability checks, optional device policies | Stale and unauthorized commands fail; emergency calls always work |
| 6. Attended assistance | Help requests, guidance cards, local camera actions | Nothing starts without local acceptance; either side can stop |
| 7. Release | OEM tests, battery, policy review, signing | Owner approval |

## Phase 2, first tasks

1. Owner creates a Firebase development project and registers `id.nggr.familycontrol`.
2. Cloud Functions: `createInvitation`, `inspectInvitation`, `acceptInvitation`, `revokeDevice`, with rate limits.
3. Replace the deny-all rules path by path, each with cross-family, role escalation and revoked credential tests.
4. Implement `BackendServices` in `app/src/prod` and store the device credential with Android Keystore.
5. Test pairing on two physical phones.

## P0 acceptance checklist

- [x] The same APK offers both roles
- [x] Choosing a role opens nothing without enrollment
- [x] A child session cannot open parent screens
- [x] Role change needs a secure reset
- [x] Missing data is shown as missing
- [ ] Guardian identity verified by a server
- [ ] Cross-family access rejected by a server
- [ ] Used and expired invitations rejected by a server
- [ ] Real usage summary with the child's permission
- [ ] Account and data deletion
