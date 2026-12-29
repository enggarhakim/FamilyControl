# Privacy

## What this version does

The demo requests no permissions, and all its values are synthetic. The `prod` environment requests network access only. It is not deployed, so no real data is collected yet.

The phone stores the chosen role and the enrollment. Backup and device transfer are disabled.

## What the server will store (Phase 2)

| Data | Purpose | Visible to | Retention |
|---|---|---|---|
| Google account ID | Recognise the guardian | Server only | Until the account is deleted |
| Guardian's Google display name | Show the child who is linked | Linked child | Until the account is deleted |
| Name given to the child's phone | Tell phones apart | Linked guardian, that child | Until the account is deleted |
| Rules and their history | Show what was changed | Linked guardian, that child | See open point below |
| Battery percentage | Device status | Linked guardian, that child | Latest value only |
| Time of last sync | Show how fresh the data is | Linked guardian, that child | Latest value only |
| Codes (as HMAC) and failure counters | Pairing and protection against guessing | Server only | Removed daily after they expire |

Open point: removal of old history and account deletion are not built yet.

## Planned collection (Phase 3)

| Data | Purpose | Visible to | Retention |
|---|---|---|---|
| App name and daily foreground time | Usage summary | Linked guardian, the child | 30 days |

## Never collected

Messages, contacts, passwords, notifications, browsing content, location, files, camera, microphone, periodic screenshots, screen recordings. There are no ads, analytics or data sales.

## Rules for every phase

- The child sees that the app is installed, who is linked and what is shared.
- Live screen sharing needs the child's acceptance and Android's own consent for every session.
- A missing permission is shown as missing data, never as invented numbers.
- Unlinking revokes access before local data is deleted.

## Before distributing outside the family

- [ ] Publish a privacy policy and an account deletion path
- [ ] Review Indonesian personal data protection law, including the rules for children's data, with a qualified adviser
- [ ] Complete the Google Play Data safety form and families declarations
- [ ] Keep `isMonitoringTool=child_monitoring` and the persistent monitoring notification (needed from Phase 3)

This checklist is not a statement of legal compliance.
