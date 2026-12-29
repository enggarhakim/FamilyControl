# Testing

## Automated

| Suite | Command | Covers |
|---|---|---|
| Domain | `./gradlew :core:domain:test` | Role lifecycle, navigation guard, usage, bedtime, limits, invitations, reset |
| UI (Robolectric) | `./gradlew :app:testDemoDebugUnitTest` | Both enrollments, wrong and expired codes, rules, unlinking, recreation, denied permission, dark mode, manifest |
| Firestore rules | `cd backend && npm test` | Four kinds of client are denied every read and write |
| Lint | `./gradlew :app:lintDemoDebug` | Android checks |

Add `-PscreenshotDir="$PWD/build/screenshots"` to the UI command to save screenshots. Run the **Screenshots** workflow to refresh `docs/screenshots`.

## Manual, on two phones

Not run yet. Record phone model, Android version, date and result.

1. Install the same APK on both phones and enroll one per role as described in the README.
2. Force-close and reopen: each phone returns to its own role.
3. Rotate, use the back gesture, and set the largest font size: no text is cut off and no control is unreachable.
4. TalkBack: the chart reads one sentence per day and all buttons have names.
5. Turn on dark mode.
6. Unlink the child phone with a wrong code, then with the right one.
7. In Android settings, confirm that the app requests no permissions.

## Not covered

Real accounts, communication between phones, real usage data, screen sharing and performance. These belong to later phases.
