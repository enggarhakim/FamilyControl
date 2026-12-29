# Release

There is no release build yet. `app-demo-debug.apk` is signed with a debug key and is for testing only.

Each CI run creates a new debug key, so a newer debug APK may not install over an older one. Uninstall the old version first.

## Needed before the first release

- [ ] Phases 2 and 3 done, including two-phone tests
- [ ] Separate Firebase projects for development and production, created by the owner
- [ ] Release keystore created and kept by the owner, supplied to CI as an encrypted secret
- [ ] R8 enabled and the shrunk build tested
- [ ] Items in [PRIVACY.md](PRIVACY.md) completed
- [ ] Target API re-checked against current Google Play rules
- [x] A licence chosen for this public repository (Apache 2.0 with `NOTICE`)

Nothing is deployed, published or signed without the owner's approval. The server uses free plans ([BACKEND_SETUP.md](BACKEND_SETUP.md)). A TURN server for Phase 4 has bandwidth costs; check the price before activation.
