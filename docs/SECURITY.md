# Security

## Threats and controls

| Threat | Control | Still needed |
|---|---|---|
| Child picks the parent role | Role choice opens nothing. The Worker accepts guardians only with a Google sign-in | Test with a real account |
| Switching role to gain access | Only through `SecureReset`. The approval code and the revocation are one server step | |
| Guessing or replaying a code | Single use, 10 minutes, lock after 5 failures per network and 50 in total within 15 minutes | |
| Family A reads family B | Membership is checked on every request by the rules and the Worker | |
| Lost or stolen child phone | The guardian revokes it; its token stops working at once | |
| Child phone uploads for another phone or invents fields | The Worker takes the phone from the verified identity and keeps only checked fields | |
| Leaked database | Codes are stored as an HMAC with a server secret | |
| Modified app calls the server | Every rule is enforced on the server | App Check before wider use |
| Demo data in production | Separate source sets; `demoRelease` does not exist | |
| Leaked secrets | None are in the repository. Server secrets live in Cloudflare | |

## Known limits

- The demo sign-in and both demo codes are public. They protect nothing.
- Clearing app data or uninstalling removes the local role. The server still lists that phone until the guardian revokes it.
- Fifty wrong codes within 15 minutes block pairing for everyone until the period ends. This protects codes at the cost of availability.
- A child who controls the phone can turn usage access off or clear the app. The guardian sees missing data, not a block.
- Uploads are not rate limited. A modified app of a linked phone could use up the free daily quota.
- This repository is public. Never commit `google-services.json` for production, keys or real family data.

## Hard limits for all phases

No hidden mode, AccessibilityService, remote input, notification reading, background camera or microphone, or stored screen frames. The manifest tests in `DemoAppTest` and `ProdAppTest` fail the build if an unexpected permission appears. When a phase needs one, change the test in the same commit and explain why in `DECISIONS.md`.
