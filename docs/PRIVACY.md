# Privacy

## What this version does

Phase 1 declares no permissions and no services. All values on screen are synthetic. Only the chosen role and a demo enrollment are stored on the phone. Backup and device transfer are disabled.

## Planned collection (Phase 3)

| Data | Purpose | Visible to | Retention |
|---|---|---|---|
| App name and daily foreground time | Usage summary | Linked guardian, the child | 30 days |
| Battery percentage | Device status | Linked guardian, the child | Latest value only |
| Time of last sync | Show how fresh the data is | Linked guardian, the child | Latest value only |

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
