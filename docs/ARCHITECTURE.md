# Architecture

```text
app/                 the only Android application module
  src/main/          UI, view model, role controllers, local session storage
  src/demo/          DemoBackend with synthetic data
  src/prod/          backend that refuses everything until Phase 2
core/domain/         pure Kotlin: roles, navigation guard, usage, policy, invitations, reset
backend/             Firestore rules (deny all) and emulator tests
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

These are client-side guards against mistakes. They are not a security boundary: a modified client can bypass them. Phase 2 enforces the same rules on the server.

## Data states

`Load` covers loading, ready, empty, permission missing, offline with cached data, and failed. A day without data is null, never zero. `Freshness` has no "offline" value because a late sync does not prove that a phone is disconnected.
