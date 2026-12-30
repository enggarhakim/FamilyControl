# Architecture

```text
app/                 the only Android application module
  src/main/          UI, view model, role controllers, local session storage
  src/demo/          DemoBackend with synthetic data
  src/prod/          Firebase and Worker client; refuses everything without configuration
core/domain/         pure Kotlin: roles, navigation guard, usage, policy, invitations, reset
backend/worker/      server functions for Cloudflare Workers
backend/             Firestore rules, unit and emulator tests
```

## Role lifecycle

`ChoosingRole -> Onboarding(role) -> Enrolling(role) -> Active(role, binding)`

- `SessionState.reduce` is the only forward path. Skipping disclosure or enrolling as another role returns null.
- `Active` accepts no events. The only way out is `SecureReset`: authorize, revoke, clear local data, then return to role picking. If authorization or revocation fails, the enrollment stays.
- `DataStoreSessionStore` saves the state together with the environment name. State from another environment is ignored.

## Isolation of the two roles

1. `AccessGuard` opens a destination only for an active enrollment of the same role.
2. `BackendServices.parent()` and `child()` return null for any other session, and the two repository interfaces share no write operations.
3. `AppViewModel` creates one role controller per enrollment and cancels its scope on reset.

These are client-side guards against mistakes. They are not a security boundary: a modified client can bypass them. The server enforces the same rules.

## Server

```text
app (prod) --reads, own status--> Firestore, limited by firestore.rules
app (prod) --everything that grants, changes or ends access--> Worker --> Firestore
```

- `families/{f}/members/{uid}` is the only source of authority. The rules and the Worker read it on every request, so revoking takes effect at once even though a token lives longer.
- A guardian signs in with Google and gets one family. A child phone gets an identity of its own, `device_{id}`, through a custom token that the Worker issues when an invitation is accepted. Custom-token users can never act as guardian.
- Codes are stored as an HMAC with a server secret. Each decision runs in one Firestore transaction, so two phones cannot use the same code.
- `service.js` contains all decisions and knows nothing about HTTP or Firestore. The same scenarios run against memory and against the emulator.
- Firestore keeps its cache in memory only; family data is not written to the phone.

## Usage

```text
Android usage events --> UsageReader --> UsageAggregator (core/domain) --> Worker --> usageDays/{date}
```

- `SyncWorker` runs about every 30 minutes with a connection. It repeats the last sent day and adds newer ones. An upload replaces the whole day, so repeating it is harmless.
- `SharingRecord` keeps the start of sharing and the last sent day. Android's own event log is the only buffer.
- The phone also reports whether usage access is on. The guardian then sees the reason instead of an empty chart.
- `ChildMonitor` follows the session: a linked child phone has the regular sync and the notification, every other state has neither.
- Deleting an account closes the family first, then removes phones, data and finally the guardian's record. An interrupted deletion is completed by repeating it or by the next sign-in.

## Data states

`Load` covers loading, ready, empty, permission missing, offline with cached data, and failed. A day without data is null, never zero. `Freshness` has no "offline" value because a late sync does not prove that a phone is disconnected.
