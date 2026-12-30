# Testing

## Automated

| Suite | Command | Covers |
|---|---|---|
| Domain | `./gradlew :core:domain:test` | Role lifecycle, navigation guard, usage, foreground time from events, bedtime, limits, invitations, reset |
| UI (Robolectric) | `./gradlew :app:testDemoDebugUnitTest` | Both enrollments, wrong and expired codes, rules, unlinking, recreation, denied permission, dark mode, linked phones, manifest |
| Production app | `./gradlew :app:testProdDebugUnitTest` | Server client, refusal without configuration, permission list, reading usage, permission screens, sync schedule and notification |
| Server functions | `cd backend && npm run test:unit` | Pairing, replay, expiry, guessing, other families, revocation, tokens, usage uploads, retention, account deletion. No emulator needed |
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
9. Child phone: turn on usage access from the home screen. If the switch is greyed out (Android 13 and later, app installed from a file), open App info, the three-dot menu, then allow restricted settings.
10. Use a few apps for some minutes, tap "Kirim data sekarang", and compare the result with Digital Wellbeing. Small differences are expected.
11. Turn usage access off: the guardian sees the missing permission after the next sync, and no numbers.
12. Restart the child phone without opening the app: the notification returns and data arrives within about 30 minutes.
13. Leave the child phone offline over midnight, reconnect: both days arrive.
14. Swipe the notification away: it returns with the next sync.
15. Delete the account on the guardian phone: the child phone shows that it is no longer linked and can start again.

## Not covered

Real Google accounts, a deployed server and communication between real phones. Usage events are simulated in tests; phone makers can differ. Screen sharing and performance belong to later phases.
