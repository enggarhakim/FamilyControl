# Privacy

## What this version does

The demo requests no permissions, and all its values are synthetic. The `prod` environment can read app usage after the child turns on usage access in Android's settings. It is not deployed, so no real data is collected yet.

The phone stores the chosen role, the enrollment, when sharing started and the last day that was sent. It stores no usage data. Backup and device transfer are disabled.

## What the server will store

| Data | Purpose | Visible to | Retention |
|---|---|---|---|
| Google account ID | Recognise the guardian | Server only | Until the account is deleted |
| Guardian's Google display name | Show the child who is linked | Linked child | Until the account is deleted |
| Name given to the child's phone | Tell phones apart | Linked guardian, that child | Until the account is deleted |
| Rules and their history | Show what was changed | Linked guardian, that child | Rules: until the account is deleted. History: 30 days |
| App name, package name and daily foreground time | Usage summary | Linked guardian, that child | 30 days |
| Whether usage access is on | Explain missing data | Linked guardian, that child | Latest value only |
| Battery percentage | Device status | Linked guardian, that child | Latest value only |
| Time of last sync | Show how fresh the data is | Linked guardian, that child | Latest value only |
| Codes (as HMAC) and failure counters | Pairing and protection against guessing | Server only | Removed daily after they expire |

Only apps that can be opened from the home screen are listed, and nothing from before the pairing is read. If the child turns usage access off and on again, the days since the last upload are included, because Android itself keeps recording them.

A guardian can delete the account in the settings. That ends the access of all phones and removes the family's data. Two things can remain: the sign-in entry in Firebase Authentication when Google asks for a recent sign-in, and the entries of the child phones there, which contain only a random ID.

After a phone is unlinked, its usage and history expire after 30 days. Its entry with the phone name stays until the account is deleted.

## Never collected

Messages, contacts, passwords, notifications, browsing content, location, files, camera, microphone, periodic screenshots, screen recordings. There are no ads, analytics or data sales.

## Rules for every phase

- The child sees that the app is installed, who is linked and what is shared.
- Live screen sharing needs the child's acceptance and Android's own consent for every session.
- A missing permission is shown as missing data, never as invented numbers.
- Unlinking revokes access before local data is deleted.

## Before distributing outside the family

- [ ] Publish a privacy policy and a web page for account deletion (deletion in the app exists)
- [ ] Review Indonesian personal data protection law, including the rules for children's data, with a qualified adviser
- [ ] Complete the Google Play Data safety form and families declarations
- [ ] Keep `isMonitoringTool=child_monitoring` and the persistent monitoring notification

This checklist is not a statement of legal compliance.
