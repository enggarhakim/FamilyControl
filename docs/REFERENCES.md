# References

Checked on 2026-12-29. No third-party project code was copied. Repository source was not inspected in this phase; the facts below come from public listings and must be re-checked before any reuse.

| Project | Licence | Last seen version | Use |
|---|---|---|---|
| [ScreenStream](https://github.com/dkrivoruchko/ScreenStream) | MIT | 4.4.2, July 2026 | Phase 4: consent flow and capture lifecycle |
| [TimeLimit](https://timelimit.io/) | GPL-3.0-only | 7.5.0, July 2026 | Concepts only. Do not copy code without a licence decision by the owner |
| [Test DPC](https://github.com/googlesamples/android-testdpc) | Apache-2.0 | Last push January 2025 | Phase 5: documented device policies |
| TeamViewer QuickSupport, AnyDesk | Proprietary | Not evaluated | Phase 6 |

## Platform facts used

- [MediaProjection](https://developer.android.com/media/grow/media-projection): consent is needed before every capture session. On Android 14 and newer a consent result cannot be reused, and a `mediaProjection` foreground service is required.
- [Google Play target API](https://support.google.com/googleplay/android-developer/answer/11926878): new apps and updates must target API 36 since 31 August 2026.
- [isMonitoringTool](https://support.google.com/googleplay/android-developer/answer/12955211): monitoring apps must declare it; parental apps use `child_monitoring`.
- [AGP 9.6 notes](https://developer.android.com/build/releases/agp-9-6-0-release-notes): API 37 is the highest supported level.

## Server facts used

- [Firestore REST](https://firebase.google.com/docs/firestore/reference/rest): transactions, `batchGet` and preconditions.
- [Custom tokens](https://firebase.google.com/docs/auth/admin/create-custom-tokens): RS256, valid for at most one hour.
- [Cloudflare Workers limits](https://developers.cloudflare.com/workers/platform/limits/): free plan quotas.

## Bundled assets

Icon paths in `AppIcons.kt` come from Google Material Icons, Apache-2.0.
