# Testing

## Automated

| Suite | Command | Covers |
|---|---|---|
| Domain | `./gradlew :core:domain:test` | Role lifecycle, navigation guard, usage, bedtime, limits, invitations, reset |
| UI (Robolectric) | `./gradlew :app:testDemoDebugUnitTest` | Both enrollments, wrong and expired codes, rules, unlinking, recreation, denied permission, dark mode, linked phones, manifest |
| Production app | `./gradlew :app:testProdDebugUnitTest` | Server client, refusal without configuration, permission list |
| Server functions | `cd backend && npm run test:unit` | Pairing, replay, expiry, guessing, other families, revocation, tokens. No emulator needed |
| Firestore | `cd backend && npm test` | The same server scenarios plus the access rules, in the emulator |
| Lint | `./gradlew :app:lintDemoDebug :app:lintProdDebug` | Android checks |

Add `-PscreenshotDir="$PWD/build/screenshots"` to the UI command to save screenshots. Run the **Screenshots** workflow to refresh `docs/screenshots`.

## Manual, on two phones

Not run yet. Record phone model, Android version, date and result.

1. Install the same APK on both phones and enroll one per role as described in the README.
2. Force-close and reopen: each phone returns to its own role.
3. Rotate, use the back gesture, and set the largest font size: no text is cut off and no control is unreachable.
4. TalkBack: the chart reads one sentence per day and all buttons have names.
5. Turn on dark mode.
6. Unlink the child phone with a wrong code, then with the right one.
7. In Android settings, confirm that the demo app requests no permissions.
8. After the first deployment: pair two phones with a real Google account, try a used and an expired code, revoke the child phone and check that it loses access.

## Not covered

Real Google accounts, a deployed server and communication between real phones. Real usage data, screen sharing and performance belong to later phases.
