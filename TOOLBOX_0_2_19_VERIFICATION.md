# Tebza Toolbox 0.2.19 — precise live Smart Select text

The regression was that an accessibility provider can return the same paragraph-sized rectangle for each reported character. The older overlay repeatedly composited partially opaque glyph rectangles, which could appear as an opaque paragraph while Copy returned the selected word. The corrected index validates independent character/grapheme rectangles and never uses whole-node geometry as a precise character position. The overlay renders a single translucent union. The nearest endpoint is used if two handle hit areas overlap.

A WebView or similar surface can also expose on-screen text without usable Android character geometry. Tapping unindexed/coarse text explicitly requests a single Android per-window source frame and locally derives actual English OCR symbol bounds; the original app stays visible beneath the selection UI. No screenshot preview, background reading, screen recording or disk result is used. Native text with reliable bounds remains immediate. OCR is labelled, confidence/complete-word geometry is checked and recognition can still be imperfect. Before Copy/Share of an optical selection, the selected symbol pixels are compared against a fresh secure eligibility-checked source frame and changed selections are rejected.

The same Smart Select shortcut ID, package, service, consent, normal freezer lifecycle, 190-utility catalog and existing in-app updater are preserved. Android secure-source rejection and sensitive-field restrictions remain in force. Android first-time accessibility consent is required; no independent root or secure bypass is added.

## Exact artifact provenance

- Public baseline 0.2.18: commit `da313be11d13b3fea305f572523a90b32977f393` and source SHA-256 `5e1fd091cf217c1ced8c385cf97fd3e024c256406135c90f26809d6c88ec2f47`.
- Candidate production commit `ba13fb00b0112728244f0f27cbaaa62f44412bcb`; [exact CI verification](https://github.com/tbzmike/TebzaToolbox/actions/runs/53010315150).
- CI archive SHA-256 `5f72bec39515c61b3d55a4ecf5c434f581a6fda691c65dbd14139886451991ff`. Unsigned APK `ebf007153ae68777c71080fc8d1b84101bc5b7b3acc0031817cbe9ee1ac1589d`; disposable test-signed APK `e8c3f7807931fbf768d4988ffea367c99afe2f72e540f9c47976e0d994398f99`.
- Original-signed production APK 5,840,652 bytes; SHA-256 `b0ac9ec316998ba3d456c1e236a59564bd797a9e758f2ed9b3013f3e9f5ad285`. All 238 non-META-INF files byte-identical between unsigned, disposable test-signed and original-signed APKs; canonical digest `6d8ba268a4739e8eb02123a155a274cf4658b8f7b0d6da24e5b66b2e41cb7c1d`. Original certificate SHA-256 `6a9bec83942793f1d1bd55aac82042e6f76944f44003807d6eacb5f5da200a57` preserved. Package za.co.tebza.toolbox, versionName 0.2.19, versionCode 21, minimum Android 8, native text and optical live geometry on Android 14+ where permitted.

## Native critical gates — Android 14 and 16

The synthetic source activity used Android's real accessibility TextView, a deliberately coarse provider returning an identical paragraph rectangle for each character, and a real Android WebView rendering HTML. Exact native proof [Android 14](https://github.com/tbzmike/TebzaToolbox/actions/runs/53010315150/job/164138619509) and [Android 16](https://github.com/tbzmike/TebzaToolbox/actions/runs/53010315150/job/164138619463):

- Coarse provider: selected and visually highlighted only TEBZA; copied exact TEBZA.
- Real WebView: selected and highlighted only TEBZA; copied exact TEBZA, no entire paragraph highlight.
- Optical handle: narrowed TEBZA down to one displayed T; exact clipboard T.
- Optical handle: extended over two lines with separate highlight geometry; exact clipboard TEBZA TEST newline SCREEN TEXT.
- Optical source changed while visible: selected pixels changed; stale Copy refused, prior paragraph clipboard retained.
- Native screenshot evidence in run artifacts uses only synthetic app text, with visible optical label and translucent letter boxes.
- Android 14/16 protected-source decision and Android 11/16 consent/selection-first projection tests passed exact candidate. Host build, all 190 route checks, geometry, privacy policy and offline utility/update tests passed.

## Regression groups

Both Android 14 and 16 inherited native Smart Select tests passed (selection-first image rectangle/oval/lasso, original live source animation, copy/share/save, existing native exact word and handle extension, changed-source refusal, true direct Share, inaccessible Canvas region OCR, screen-off/revocation). Both also passed the existing camera/scanner/horizontal, file transfer, all 31 Everyday utilities/55 modes, PDF and Daily utility runtime instrumentation suites.

All ten original WhatsApp storage cleaner groups passed on the exact same 0.2.19 production payload, including account scope/protected duplicates, copy/ZIP/move, exact cleanup and undo, native photo/video/audio/PDF/text preview, read-only/partial/stale grant guards. Seven groups passed [original exact CI](https://github.com/tbzmike/TebzaToolbox/actions/runs/53010315150). Three fixture-only retries passed [Android 14 system launcher and longer generated media](https://github.com/tbzmike/TebzaToolbox/actions/runs/53011301676) and [Android 16 longer generated media](https://github.com/tbzmike/TebzaToolbox/actions/runs/53011382137); both exact APK SHA-256 values were checked. Original failures were a synthetic Pixel Launcher ANR before the cleaner launched and a three-second synthetic video already in Paused state before the UI dump could observe Playing. No cleaner production code differed from 0.2.18.

The inherited updater fixtures originally retained 0.2.20 as the deliberately incorrect advertised version after increasing the correct fixture offer to 0.2.20; the fixture was corrected to 0.2.21 for its negative test. Exact same canonical production APK was re-signed with a disposable CI key solely to rebuild matching instrumentation. Both Android 14 and 16 corrected fixture jobs passed [exact updater retry](https://github.com/tbzmike/TebzaToolbox/actions/runs/53011830515): scheduled discovery, constrained download, pause and exact resume, archive signer/package/advertised-version rejection, verified provider, native installer, no silent installation, stop and opt-out.

## Remaining physical limits

Physical Redmi/PixelOS, MagicOS and Samsung device behavior is not certified by emulator tests. Native precise geometry depends on application support; offline optical selection uses the bundled English OCR model and may misrecognize some rendered content, and unavailable or protected content is refused rather than inaccurately highlighted. Native Unicode grapheme boundaries are used, but comprehensive RTL and non-English OCR testing was not performed. Source app secure restrictions are never overridden by the own-result screenshot setting. The existing EdgeSwitch service exact shortcut and freeze contract remain unchanged; previous paired native A14/16 verification was for 0.2.17 with EdgeSwitch 1.0.116. Actual phone in-place installation/notification timing remains unverified.
