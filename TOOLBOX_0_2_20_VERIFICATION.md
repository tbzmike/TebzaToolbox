# Tebza Toolbox 0.2.20 — no-native live selection regression

## Cause and repair

In 0.2.19, if the source exposes no usable accessibility character positions or coarse bounds, the native index is null and the live overlay exits text mode. A direct tap then draws no region and selects nothing; the user had to discover separate region OCR. Fast taps while the native eligibility check was pending could also be discarded, and Android constrains consecutive screenshot requests.

0.2.20 keeps the live text mode after the source window passes Android's capture-eligibility check even with an empty native index, retains one explicit tap during that check, and uses actual locally recognized English OCR symbol bounds when the user taps unindexed visible text. Android screenshot interval rejection gets one bounded retry (no background loop). Native glyph selection remains preferred; no paragraph-sized fake bounds are introduced. Copy/Share continues to verify the native text or recognized pixel selection against the actual current source. Protected windows, sensitive input, changed sources, intentional revocation and screen-off restrictions are preserved. No screenshot preview, persistent source frame, extra permissions, automatic capture or screen-protection override is introduced.

The 190-utility catalog, update channel and exact Smart Select launch/service contract are unchanged.

## Exact artifact provenance

- Public 0.2.19 baseline: release tag commit `93f0f657482e70c65e760ca444a8dad0c4932658`; exact public APK SHA-256 `b0ac9ec316998ba3d456c1e236a59564bd797a9e758f2ed9b3013f3e9f5ad285`, source SHA-256 `b4246917fc705f8a5340821d4810cbeb6586d2bd339ef2df48b1aadc3c3ee5d4`.
- Production source commit `e27c7cdacb3077e7c1254e20859b4261599c0aeb`. Exact build archive [GitHub Actions](https://github.com/tbzmike/TebzaToolbox/actions/runs/53058476987), SHA-256 `44392c36b2f37c41613cc29021d72ffb0a903c08ccc03824e590d83165f4d085`, unsigned APK SHA-256 `696921c99d2718858ce1776b46e915c4ae73899d212138996789f119aec6e006`, disposable test-signed APK SHA-256 `883255d0fb3b66329bd5f27bcf07f81afa772a4005158984df5026c1565916c8`; all 238 non-META-INF files byte-identical.
- Original-signed APK: 5,840,652 bytes, SHA-256 `b4d9636e46b9b976728bf5bdad9fa595385c76a4d214f2d67676840f17c63269`; signer SHA-256 `6a9bec83942793f1d1bd55aac82042e6f76944f44003807d6eacb5f5da200a57` equals public 0.2.19; APK v2/v3 signatures and alignment verified; all 238 non-META-INF files equal exact CI payload, canonical digest `b6de0348ef2d90dc30ba55df844c39e20345c225d37b5f210aeee2b15f0f3a30`.
- Package za.co.tebza.toolbox, versionName 0.2.20, versionCode 22, minimum Android 8. Native precise live character bounds and optical direct selection require Android 14+ and the OS-permitted source.

## Native proof

The exact 0.2.19 baseline [Android 14 and 16](https://github.com/tbzmike/TebzaToolbox/actions/runs/53058476987) reproduced the no-highlight symptom on a rendered Android Canvas without usable accessibility text. The exact 0.2.20 candidate produced the desired translucent word highlight on the same fixture while preserving the live source; a test-only clipboard Activity restart was corrected in the retry using the identical candidate payload. Android 14 and 16 then passed actual Canvas rapid-tap selection and exact clipboard. Android 16 also passed actual installed Chrome rendering a synthetic loopback HTML page and direct word highlight/exact clipboard ([native retry](https://github.com/tbzmike/TebzaToolbox/actions/runs/53059132001/job/164299494324)). The Android 14 supplementary Browser fixture initially remained on Chrome onboarding; it correctly selected/copied the visible word Welcome rather than the fixture’s expected TEBZA. This first attempt does not establish actual web-page coverage on API34. Both real WebView tests passed.

Both Android 14 and 16 passed precise word selection + matching Clipboard with a real Android WebView and a deliberately incorrect paragraph-sized accessibility character provider, optical letter handle + exact Clipboard, optical multi-line paragraph + exact Clipboard, and stale pixels refused with previous Clipboard unchanged ([native glyph tests](https://github.com/tbzmike/TebzaToolbox/actions/runs/53058476987)). Both passed the inherited live-source animation, image rectangle/oval/lasso and copy/share/save, exact native word/handle and stale-source refusal, direct native text share, explicit Canvas region OCR, screen-off and revocation. Protected-source image and live-text refusals were tested on Android 14 and 16 (Android 16 retry after an input-readiness timing failure; no production change), and projection consent on Android 11 and 16.

The Android 16 runtime additionally passed scheduled updater discovery, constrained download/pause/resume, wrong advertised version/package/signature rejection, native installer/no silent installation, camera/scanner/horizontal measurement, local transfer, all 31 Everyday utilities/55 modes and PDF/Daily utility. Android 14 passed all but a transient synthetic updater download first attempt; [standalone exact-payload retry](https://github.com/tbzmike/TebzaToolbox/actions/runs/53059614096/job/164301129287) passed all updater scenarios.

All ten WhatsApp cleaner scope/preview/clean/transfer/permission groups passed on the same tested payload across Android 14 and 16. The host geometry, 190-route catalog, offline utilities and updater checks also passed.

## Limitations

Physical Redmi/PixelOS, Honor, Xiaomi HyperOS and Samsung devices are not certified by emulator tests. Native accessible geometry depends on each app; bundled OCR is English and may misrecognize some content. Protected content cannot be bypassed, and Android can block capture or hide accessibility data. No actual phone installation or battery performance is claimed.
