# Security

## Threats and controls

| Threat | Phase 1 | Still needed |
|---|---|---|
| Child picks the parent role | Role choice opens nothing; enrollment is required | Real guardian authentication (Phase 2) |
| Switching role to gain access | Only through `SecureReset`; child needs guardian approval | Server revocation (Phase 2) |
| Guessing or replaying an invitation | Reference rules: single use, 10 minutes, lock after 5 failures | Same rules on the server (Phase 2) |
| Family A reads family B | Firestore denies everything | Narrow rules with cross-family tests (Phase 2) |
| Demo data in production | Separate source sets; `demoRelease` does not exist | |
| Leaked secrets | None exist; `.gitignore` covers key and config files | Secret manager, Keystore (Phase 2) |

## Known limits

- The demo sign-in and both demo codes are public. They protect nothing.
- Clearing app data or uninstalling removes the local role. From Phase 2 the server must treat that device as unlinked and tell the guardian.
- This repository is public. Never commit `google-services.json` for production, keys or real family data.

## Hard limits for all phases

No hidden mode, AccessibilityService, remote input, notification reading, background camera or microphone, or stored screen frames. `DemoAppTest.manifestRequestsNoPermissionsAndNoServices` fails the build if a permission or service appears. When a phase needs one, change that test in the same commit and explain why in `DECISIONS.md`.
