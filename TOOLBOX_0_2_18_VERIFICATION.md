# Tebza Toolbox 0.2.18 verification

Package `za.co.tebza.toolbox`; version 0.2.18 / code 20. Original signing certificate SHA-256: `6a9bec83942793f1d1bd55aac82042e6f76944f44003807d6eacb5f5da200a57`.

Production commit `6ddf0507d366c2f49ec78d217e1f1bda86503ebc` was built in [exact candidate CI](https://github.com/tbzmike/TebzaToolbox/actions/runs/53001449101). Unsigned APK SHA-256 `539cd429d01d906a5b7fa166e892a0ff17955bc5a74ecb079bf82b7bb84956e8`. All 237 non-META-INF APK entries in the owner-signed release are byte-identical to that exact tested payload. Release signed APK SHA-256 `83007b68b085509d17210b6e64f3fd56d9dad9226ba53b6f6d89c87475e9638e`.

Host and build passed: 190 distinct compiled shortcut IDs/names/icons/VIEW routes; static exact media policy; geometry, catalog, browser utility, updater and numerical regression tests. Native Android 14/16 same-certificate test upgrade, Smart Select, Camera, Transfer, Everyday, Quality and Updater instrumentation passed. Projection Android 11/16 and secure-content Android 14/16 passed.

## WhatsApp storage cleaner: real Android synthetic-media tests

All five groups passed independently on Android 14 and 16. The two permission/safety tests ran in the original exact candidate CI. Eight UI groups passed in [fixture-only retry](https://github.com/tbzmike/TebzaToolbox/actions/runs/53002211552), which consumed the original CI artifact and verified both original APK SHA-256 hashes before running. Earlier fixture-only failures were a DocumentsUI Back/breadcrumb transition, tapping the permission dialog title instead of Allow, tapping the search field whose text matched a filename instead of the media tile, and using shell cat for exact binary byte checks. Retry fixed those fixture operations; production source and APK remained unchanged.

- Scope: actual Android Storage Access Framework grants for regular WhatsApp and Business synthetic paths, exact SHA-256 duplicates retaining oldest and protected copies, selected-file-only review, drag selection.
- Preview: native image zoom, Android media playback (generated MP4/OGG), PDF and text previews.
- Cleanup: verified backup before removal, preserved pinned/oldest and excluded backups/chat database paths, byte-exact restored copies, cancelled cleanup left originals untouched.
- Transfer: verified local ZIP with exact content and valid CRC, byte-exact copy, no overwrite on destination collision, safe reversible move out of Business folder.
- Safety: real read-only SAF grant, mutation refusal for protected/cancelled/stale files, partial success on writable peer, exact restore, simulated newly written file inside previously scanned empty folder preserved.

No personal WhatsApp files or account data were used. Physical Redmi/Honor/Samsung behavior, OEM/cloned/private-profile visibility and unavailable document codecs are not certified. Separate clone folders must be visible and explicitly granted by Android; no bypass of private storage. Direct nonrecursive empty-directory removal can be denied by Android, in which case the folder is left untouched; test verifies concurrent-content refusal, not physical-device permission. Permanent trash deletion and local report export are available, but were not exercised as separate native UI verification phases. No physical reclaimed-byte claim while verified backups remain on that volume. Restore or export app-private Trash before uninstalling or clearing Toolbox app data.

The stable release source preserves 0.2.17 verification history and existing production utility source, plus the new cleaner and its native/host fixture source. Transient GitHub workflow files used only by staging/retry branches are excluded from the stable tree. No signing key, password or build output is included.
