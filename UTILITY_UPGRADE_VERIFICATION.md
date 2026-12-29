# Tebza Toolbox 0.2.9 verification

Production APK SHA-256: `5d5f02f5339d9199891d19537eb0a5b015922e573f2f8c88fb7258e2743e52e9`

Original signing certificate SHA-256: `6a9bec83942793f1d1bd55aac82042e6f76944f44003807d6eacb5f5da200a57` (matches 0.2.8). Version name 0.2.9, code 11. Package remains za.co.tebza.toolbox.

[Verification run 52633339366](https://github.com/tbzmike/TebzaToolbox/actions/runs/52633339366) on exact stage commit 044fa77341f0633ee4daa1cfc18ca116a95a16e6. All three jobs passed.

- Browser regression: all 188 tool routes opened without errors; existing scanner, camera permission/lifecycle, GPS segmentation, calculator, audio and file export regressions, camera geometry and horizontal length tests passed. New actual output checks: fixed-aspect touch photo crop/rotation/flip/greyscale PNG, gallery import + combined PDF document page count and orientation, PDF order/deletion/rotation/stamps, true two-channel WAV and fade samples, speedometer distance and invalid-fix rejection, units and CSV. The What's New screen links to the upgraded tools.
- Android 15 and 16: original-signed in-place upgrade from 0.2.8, camera permission denial/regrant, shutter visible before scroll, horizontal length direct link, update scheduler retained. Instrumented WebView tests use a disposable signer on otherwise identical APK contents: actual camera capture and viewport, local synthetic gallery input + two-page PDF, photo PNG rotation, GPS trip fixtures, gravity math and sensor shutdown/background resource release. Both instrumentation runs returned success. Every packaged asset matched source and Android asset whitelist.
- No physical phone, OEM-specific camera/ROM, actual gallery-provider or native export-picker interaction, hardware GPS accuracy, or battery consumption certification. Browser and instrumentation inputs are simulated, and image processing/file limits are deliberate.
- Scanner pages remain in memory only until export; PDF stamps are not redaction. Office formats and other gaps remain in ALL_TOOLS_PARITY.md.
