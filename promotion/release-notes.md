## Automatic updates inside Toolbox

- Automatic daily update checks now download the latest stable APK inside Toolbox on an unmetered network with sufficient battery, by default. Change the preference in App Updates.
- Download progress, pause, resume, stop/discard, retry and installation are available in Toolbox and update notifications. Explicit approval is required for metered downloads. Android always asks before installation; a one-time Allow from this source permission may be needed.
- Strict official HTTPS APK metadata, size and available SHA-256 verification, exact package/version and installed signing certificate validation. APK remains in private storage until a read-only installer grant. No persistent idle downloader.
- Previous 188 utilities, scanner, Everyday tools and transfer behavior retained.

Verified on Android 15 and Android 16 emulators, including original-signed upgrade, actual scheduled discovery/download, pause/resume, native installer UI, stop and opt-out, plus previous camera and utility checks. [Verification evidence](https://github.com/tbzmike/TebzaToolbox/blob/6cb504aaf2de25419476ec88472c0e07b083ca82/TOOLBOX_0_2_13_VERIFICATION.md). Actual phone/OEM scheduling and hardware behavior still require physical testing.
