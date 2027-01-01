# Tebza Toolbox

An Android toolbox with 190 searchable entries for everyday tasks, measurements, camera work and calculations. Save favourites, use light or dark mode, and open individual tools directly from EdgeSwitch.

**[Download the signed APK](https://github.com/tbzmike/TebzaToolbox/releases/latest)** · [All tools and launch links](tools.tsv) · [Release history](https://github.com/tbzmike/TebzaToolbox/releases)

**Latest stable: Tebza Toolbox 0.2.22.** Genuine Smart Select reconnect after ordinary app thaw, bounded callback wait, rapid text selection and matching clipboard; all 190 tools and the .21 cleaner retained. Tested with EdgeSwitch 1.0.121 on Android14/16; physical devices remain separate verification. [Direct APK](https://github.com/tbzmike/TebzaToolbox/releases/download/v0.2.22/TebzaToolbox-0.2.22.apk) · [Source ZIP](https://github.com/tbzmike/TebzaToolbox/releases/download/v0.2.22/TebzaToolbox-0.2.22-source.zip) · [Release and SHA256](https://github.com/tbzmike/TebzaToolbox/releases/tag/v0.2.22)

## WhatsApp storage cleaner (0.2.21)

Open the dedicated searchable **WhatsApp storage cleaner** utility for a category-first storage overview. Toolbox automatically looks for the known WhatsApp and WhatsApp Business shared-media locations (including visible storage volumes and legacy paths), reuses exact existing grants, and begins a local read-only scan on opening. Android may require a one-time folder approval per account; the focused chooser opens the suggested Media folder where supported. No broad storage or root permission is requested. Separately exposed clone folders can be granted individually; inaccessible profiles are not scanned. No files are deleted automatically.

- The dashboard shows total readable file count and bytes, distinct Videos, Images, Audios, Documents, Voices, GIFs, Stickers and other categories. Open a category for a responsive thumbnail grid or detailed list, account, date, size and sorting filters. Sent/Received are based on known folder organization, not message history; unknown direction stays in All. Exact Duplicates verifies contents, marks group counts and retains oldest/protected/ambiguous files. 

- Tap any tile for local photo zoom, Android-supported media playback, PDF/text preview or an explicit read-only compatible document viewer. Long-press or tick to select; toggle drag selection to sweep across tiles, then turn it off to scroll. Review only selected files before acting.
- Smart picks use exact SHA-256 with size grouping, retain the oldest known copy and tied/unknown timestamps conservatively, skip protected items, verified Sent paths, configurable large/age thresholds.
- Protect important files persistently by their exact media identity. Cleanup copies and verifies originals in private temporary Trash before removal; restore exact original filenames, refuse collisions, permanently delete only explicitly selected backup copies. A held backup on the same storage may not free device space. Private Trash is removed by clearing Toolbox app data or uninstalling; restore or export important backups first.
- Copy/move to a separate authorized local safe folder and verified ZIP backup; never overwrite. Empty nested folders are opt-in and rechecked, and only atomic nonrecursive removal is attempted. Android may deny direct removal even with a SAF grant; those folders stay untouched; media roots, main categories, restoration paths, private folders, chat databases and backups remain untouched. Reports distinguish media removed, backup bytes and permanent private-trash bytes; actual physical reclaimed bytes are not guaranteed. Save a local text report explicitly.
- Where Android blocks media access, use WhatsApp’s own Settings → Storage and data → Manage storage; a public deep link to that exact internal screen is not guaranteed. No content uploads, telemetry, background scans or cross-profile access.

See [0.2.21 verification and Android limits](TOOLBOX_0_2_21_VERIFICATION.md).

### Smart Select after delayed accessibility reconnect (0.2.22)

A direct live Smart Select shortcut now distinguishes a first-time authorization from a previously genuinely connected service. During an ordinary thaw, a previous native connection (or current exact native authorization) gets a bounded callback-driven wait for Android to reconnect before the setup screen appears; a small translucent progress indicator and Cancel are provided. The native Text button now arms selection synchronously on touch release so a following rapid word tap cannot be interpreted as an image gesture while Android posts its default click. Keyboard and accessibility activation use the same button click. Only the actual native accessibility service connection can open the live selector. No auto-grants, permanent polling, background capture, forced screen sharing or automatic editor. Android and EdgeSwitch remain responsible for authorization and actual service connection.

See [0.2.22 verification and limits](TOOLBOX_0_2_22_VERIFICATION.md).

### Smart Select live text coverage (0.2.20)

The [0.2.20 release](https://github.com/tbzmike/TebzaToolbox/releases/tag/v0.2.20) fixes direct text selection in apps with missing native character positions: tap an actual visible word for explicit local English OCR, with precise recognized glyphs and matching clipboard. Faster taps are retained; protected and stale sources are refused. Real Android 14/16 Chrome, Canvas, WebView and exact EdgeSwitch 1.0.119 Search / frozen Recents verification passed; physical OEM testing remains outstanding. [Exact release source](https://github.com/tbzmike/TebzaToolbox/tree/v0.2.20) · [Verification](https://github.com/tbzmike/TebzaToolbox/blob/v0.2.20/TOOLBOX_0_2_20_VERIFICATION.md).

### Smart Select precise glyph selection (0.2.19)

Distinct validated character/grapheme rectangles are used to paint a single translucent highlight; repeated or paragraph-sized native rectangles are rejected, not presented as a precise highlight. Tapping coarse exposed text starts explicitly requested English OCR geometry in place, then lets the user select visible words and individual recognized symbols; source changes are refused at Copy/Share. OCR recognition may be imperfect and non-English content or protected sources cannot be guaranteed. No screenshots are previewed or saved by live text selection. Existing region OCR remains available. See [0.2.19 verification](TOOLBOX_0_2_19_VERIFICATION.md).

### Release 0.2.18 verification

The exact production APK passed the inherited Android 14/16 utility and Smart Select checks, Android 11/16 projection and Android 14/16 protected-screen checks, plus five separate synthetic WhatsApp cleaner native groups on Android 14 and Android 16. See [verification details](TOOLBOX_0_2_18_VERIFICATION.md).

## Get started

1. Download the APK from the latest release and open it on Android.
2. Search for a utility such as Colour detector, Spirit level or Steel sheet mass.
3. In EdgeSwitch, choose **Refresh app shortcuts** if the tools are missing. No extra app drawer icons are required.

## Compatibility

Android package `za.co.tebza.toolbox`. Install over 0.2.4 or an earlier compatible signed version without uninstalling. Use a current Android System WebView. The half-circle button switches between following Android, light or dark. Pure black is optional. Tap the three horizontal lines to select a category. The list includes formulas and conversions.

### Automatic live tools

Opening a live camera, sound meter, tuner, microphone monitor, GPS or sensor tool starts the corresponding local preview/readings without an extra Start button. Android still asks for any missing permission; a grant resumes the selected tool. Leaving a live tool or moving it to the background releases sensors and streams; returning resumes passive previews unless stopped/frozen. Photos, recording, dictation, torch activation, IR transmission and peer sharing remain explicit actions. Sensor availability depends on the phone.

### Updates

Tebza Toolbox checks the official GitHub stable release approximately once daily when Android allows network access and the battery is not low. The OS-scheduled check does not keep a service running; it survives ordinary process removal and reboot after initial app launch (Android may defer it after a force-stop). Notifications appear once per newer stable version if Android notification access is granted. Open the three-line category menu → Check for updates to enable or disable background checks, check manually, or view the official download page. Version 0.2.13 automatically downloads the verified APK on an unmetered connection with sufficient battery by default. Change this in the update screen. A manual download can use metered data only after approval. Pause, resume, stop, retry, progress and install are available in Toolbox / notifications. Android always requires installation confirmation and may require the one-time Allow from this source permission.

The Android app uses local assets. No hosted service, ads or analytics. Network permission is used for paired tools and the optional GitHub update checker. Direct peer file exchange and live sharing use WebRTC between two peers without a relay. Pick the same tool on each phone, connect to the same WiFi and exchange the two generated codes privately. File Transfer also uses Android’s standard file picker and share sheet, and provides a foreground local-browser download session. Only pair with someone you trust. A host camera offer starts capture. Device control shares the camera and accepts camera torch commands. Disconnect to end. Network privacy settings, local network isolation, Android restrictions or unsupported WebView features may prevent pairing.

Favourites, recent IDs, ruler calibration, theme, notes, lists and office drafts are stored on device. Use Copy or export controls to send data to clipboard or user-chosen files. Speech and calendar actions use installed Android providers. Screen recording uses a foreground service after explicit Android consent and saves video without audio in Movies on Android 10+. Stop it from the system indicator or the app. It can continue after you leave the app.

## Scope and limits

- Sensor inventory lists the phone's reported hardware. A dedicated heart sensor, humidity sensor, barometer, room thermometer and IR emitter are uncommon. No battery temperature substitution. The camera night tool boosts image brightness. Sound readings use dBFS. Steps start with the first sensor reading. Angles and tap-based RPM need user input. GPS can require an outdoor fix.
- Network speed is live traffic. Bluetooth is paired Classic SPP. IR offers basic Samsung TV commands and manual codes. Device control requires torch support. Paired tools support two users. Toolbox-to-Toolbox peer transfers are capped at 20 MB. The Android share sheet and streamed local-browser mode have no fixed Toolbox file-size cap; their actual limits depend on the phone, provider and receiving app. Group playback is approximate.
- Camera scanning supports multiple queued pages and gallery imports. Text recognition is English only. Stop motion previews up to 100 frames. Photo editing supports crop, rotation, flip, brightness, contrast, saturation and JPEG/PNG export. Audio editing supports mono/stereo WAV, trim, gain and fades. Countdown is foreground only.
- Documents, slides and sheets are basic text drafts with OpenDocument export, not full Microsoft Office editors. PDF tools extract, merge, reorder, rotate and stamp pages. The file locker creates a separate encrypted copy. Keep originals until you verify recovery.
- Browser testing used simulated hardware and two local peers with loopback enabled. It does not validate physical phones, actual WiFi, OEM permissions, device sensors, or every function. Run verify.py with CHROME pointing to Chromium for the local tests. The source includes prebuilt local assets, icons and notices. Build scripts do not need npm dependencies.
## Launching tools

All 190 tools declare names, individual drawable icons and explicit VIEW intents in the main launcher shortcut XML. EdgeSwitch 1.0.91 reads that file directly. Use Refresh app shortcuts in EdgeSwitch after installing. The phone launcher may display only a subset in its long-press menu. Add launcher icon is optional. No launcher aliases need to be enabled for search. Run python3 verify_shortcuts.py after building to validate compiled resources. tools.tsv lists all direct links. Example command

    adb shell am start -a android.intent.action.VIEW -d tebzatools://open/steel_sheet_mass -p za.co.tebza.toolbox

A deep link only opens the screen. Torch activation requires a tap and camera permission. Floating mode relies on the host launcher or Android multi-window support.

## Build and test

Use Linux, Python 3, Node 20+, JDK 21, zip, Android platform 35, Build Tools 35 and Eclipse ECJ 3.40.0. Export BUILD_TOOLS as the build tools directory, ANDROID_JAR as the platform jar, ECJ as the compiler jar, KEYSTORE as the private PKCS12 file and STOREPASS as its password. Run bash build.sh. The signed APK is in out. Keep keys and passwords private.

Run node test.js for numerical checks. Install Python Playwright, set CHROME to your Chromium executable and run python3 test.py for a browser smoke test. These checks do not measure hardware accuracy or prove device compatibility.

## Device checks

Test EdgeSwitch searches for Compass, GPS speedometer, QR scanner and Device control, one launcher alias, direct link, back button and floating resize on your phone. Confirm flashlight switches off on Home. Verify ruler calibration against 50 mm, on a flat screen at the current display scaling. Check compass outdoors away from magnets. Magnetic field measures local field strength and cannot reliably detect arbitrary metals. Relative altitude is barometric and drifts with weather. Battery data is a snapshot on entry or resume. Formula estimates assume the indicated units and exclude extra fees or losses unless stated. No calibration or accuracy certification is claimed.

## 0.2.2 interaction changes

Colour detector opens a live camera preview when permission is available. The movable ring samples a patch approximately nine display pixels across. Freeze holds the frame and releases the camera. Tap the colour name for the large sample, saved colours and optional codes. Photo samples a local image. Material shows presets, Gradient blends endpoints and Custom adjusts red, green and blue. Light and camera white balance affect the suggested name and shade. Flashlight availability depends on the active camera and WebView. Saved samples and the last six calculator results stay on the device.

Other changes include illustrated instruments, activity indicators, direction names, camera guides, an offline GPS route trace, tap-to-select conversion results, remembered units, worked input examples, selected geometry diagrams, quick timer durations, voice recording feedback, signal bars and remote control buttons. The changes do not establish feature parity with every other toolbox.

Run CHROME=/path/to/chromium python3 experience_test.py to test the colour workflows and selected additional views using a simulated camera. Also run test.py, verify.py, verify_shortcuts.py and node test.js. Hardware compatibility and actual EdgeSwitch indexing require testing on Android.

### 0.2.6: offline document scanner
The Camera scanner keeps the same shortcut and now tracks four document edges in the foreground, then captures on explicit tap, rectifies perspective and defaults to enhanced colour. Choose original colour, gray or B&W, drag manual crop handles, rotate, retake or save image/PDF. Low-confidence detection keeps the original frame instead of clipping content. Camera is released after capture, when stopped, when the tool is left or backgrounded; document pixels stay on device.

### 0.2.7: utility quality
Calculator accepts typed expressions, keyboard Enter, percentage as division by 100, and 24 local history entries. Valid signed math, financial rates and slope, zero-denominator rejection, word count and date defaults are improved. Stopwatch/countdown use monotonic time, show the selected duration on reset, pause when backgrounded and release idle timers; laps display split and elapsed. GPS route segments do not connect through paused/background periods and inaccurate fixes do not add distance. CSV includes segment and accuracy; the 20,000 point cap is explicit. Traffic rate counters reset gracefully instead of showing negative speed. Audio/file async exports are guarded against leaving the active tool, trim closes its own audio context, playback pauses in background. All existing shortcut IDs retained.

### 0.2.8: scanner correction and Horizontal length
Fixed the shutter being pushed below the screen by portrait camera frames. The scanner fits the visible viewport and keeps Capture in its bottom control bar, uses an all-edge confidence check and higher-resolution camera pixels (up to 12 MP/4000px), and offers immediate four-corner review if detection is uncertain. Enhanced colour, Original, Gray and B&W, image and PDF exports remain local. A new separate Horizontal length entry uses the rear camera centre crosshair, actual gravity/accelerometer angle and a user-measured camera height to estimate distance to a ground point ahead on level ground; results are estimates, not arbitrary AR measurements. Both camera/sensor tools release resources on exit/background.
See ALL_TOOLS_PARITY.md for actual missing and partial specialist features, not just names.

Android regression guard: all local HTML script/style filenames now conform to the production WebView asset-serving whitelist; packaged assets are compared to the source. The document geometry is loaded before scanner UI. Capture errors keep the shutter available for retry rather than leaving a stuck capture state.


### 0.2.9: practical utility upgrades

- **Document scanner:** import a local photo and review its detected corners without opening the camera; queue up to 20 corrected pages in an in-memory batch, move/remove pages and export one combined PDF. Use Add page to queue the current page, then capture or import another. The live shutter and single-page JPG/PDF export remain available. Queued pages and unexported edits are cleared when leaving the scanner; export before leaving. The batch limit is 20 MB of JPEG content.
- **Photo editor:** non-destructive touch crop with free or fixed aspect proportions, rotation and horizontal flip, adjustable brightness/contrast/saturation, 1000px preview, selectable JPEG/PNG output at 1280/2048/original capped at 4000px and 12 MP. No original file is modified.
- **PDF editor:** inspect page order by source and page number, reorder/remove/rotate individual pages, retain merge and range extraction, optional Latin-character text stamps and numbered pages. This is page management, not freehand markup or redaction. Original page content stays vector when possible. Limit 20 MB/250 pages.
- **Audio editor:** preserves up to two source channels on stereo WAV export, retains mono downmix, adds edited preview, gain, peak normalization and fade in/out. Ten-minute input / 16 MB compressed file and 23 MB PCM limits; edited output is a separate copy.
- **GPS speedometer:** km/h or mph, estimated trip distance from consecutive reliable GPS speed fixes, peak speed, moving average and tracked time, reset and CSV summary. No background location tracking or distance across long gaps or inaccurate fixes.
- Same 188 IDs, icons, URI shortcuts, automatic permission-aware startup and background release policy; original signing identity. No additional permissions or cloud service dependencies. An emulator or real device is needed for native camera, file picker and hardware accuracy verification.

### 0.2.10: scanner image quality and utility refinements
- Refine detected document borders from multiple robust gradient samples and recheck capture at higher analysis resolution; keep manual crop and original image when detection is uncertain.
- Enhanced modes use a spatial paper/reference map, not global brightness, with local ink contrast, conservative colour preservation and suppression of broad shadow and narrow vertical crease shading. Optional text-baseline flattening corrects modest coherent vertical bowing when repeated text lines support it. Original bypasses these enhancements. Severe crumpling, occluded ink, glossy reflections, out-of-frame corners and ambiguous text cannot be reliably reconstructed; review the output and correct manually. No content is invented.
- Read English text from the corrected scanner page and copy/export a local editable text result. Text scanner accepts gallery images and higher-resolution captures, with local enhancement. QR scanner can decode local gallery images. OCR relies on the bundled English model.
- Paint and scribble pad now support an eraser, bounded undo/redo and single-point marks. Step counter estimates distance from measured stride, optional walking energy from weight and distance, preserves accurate pause boundaries and has reset. The estimates are not medical measurements. Random number draws use unbiased device randomness and validate ranges.
- All 188 existing routes, icons and update scheduling retained; no new permissions, network or persistent background process. Tests use generated documents and simulated sensors; physical photographs and hardware remain important.

### 0.2.11: File Transfer centre and Everyday workbenches

- **File Transfer:** select and review multiple files using the system picker, save local copies or send them using Android’s native share sheet. Quick Share, Bluetooth, messaging, email and cloud targets appear if installed, enabled and compatible with the selected file type. The chosen app owns its transfer and delivery confirmation; Toolbox does not silently upload anything. Other apps can also share files to Toolbox for explicit review, saving or forwarding.
- **Local network transfers:** a private local HTTP link and QR code let a phone, tablet or computer on the same trusted Wi-Fi/Ethernet network download selected files in a browser. The link has a random token, is not encrypted and must not be shared publicly or used on untrusted Wi-Fi. It stops when you leave or end the session, and expires automatically. Downloads are streamed, not buffered into RAM. Toolbox-to-Toolbox retains direct encrypted peer mode with explicit recipient acceptance, progress, cancel and integrity checks, limited to 20 MB per file. Both peers must use this version and keep the tool open during manual offer/answer exchange; if that is inconvenient, use Quick Share or the local browser QR instead. USB file transfer remains Android's system-managed feature.
- **Everyday:** all 31 calculation tools now have dedicated workspaces with purpose-specific inputs, multiple relevant modes where appropriate, validation, results and explanations, unit/currency handling, examples and local per-tool drafts/saved calculations. Budget and loan workbenches include detailed breakdowns and CSV export. Shopping comparisons normalize compatible units, travel/calculation tools provide meaningful time and distance outputs, and financial estimates transparently use the entered data and assumptions. Exchange rates are entered manually; there is no live financial feed or guaranteed return.
- All 188 searchable entries and shortcuts, existing camera/scanner behavior, local storage, automatic sensor startup and scheduled version notifications remain. No always-running transfer or calculator processes; only explicit transfer sessions and existing enabled update jobs use the network. Actual Quick Share visibility and sender/receiver delivery depend on device and OS support; physical-phone testing is still required.

### Tebza Toolbox 0.2.12

- PDF editor: local, explicit single-page raster preview, visual vector pen strokes, translucent highlights, outlines and Latin text stamps, undo/redo and page-aware rotations. Marks are flattened into the exported PDF copy; highlighting is not redaction. Source PDF text and page graphics are not rasterized for export. The Android renderer is used only on request; preview may be unavailable for malformed, encrypted or oversized PDFs. Existing merge, rearrange, extract, stamp and numbering remain.
- Camera scanner: narrow crease illumination correction works in both directions; gentle colour mode, precision corner loupe and optional auto-capture (off by default each session; stable high-confidence boundary required). Manual capture/crop and original-colour filter remain accessible. Severe physical folds, glare and hidden ink cannot be recovered reliably.
- Daily: multi-note, multi-checklist and independent named counters with local persistence, legacy note/checklist migration, TXT exports, editable tasks/filter/undo and custom count steps/history. Foreground timers get two additional quick presets (30 seconds and 3 minutes); stopwatch can export laps. No new background processes.
- Horizontal length: optional measured-reference angle calibration (bounded offset) and +/-1 degree sensitivity display. Still a level-ground single-ray estimate, not a certified ruler; physical calibration must be done by the user on each device.
- All 188 shortcut identities and existing sharing/Everyday functionality passed verification. See [exact signed build verification](TOOLBOX_0_2_12_VERIFICATION.md).

### Tebza Toolbox 0.2.13
- Native app updater: automatic unmetered downloads, progress, pause/resume, stop/retry and Android installation.
- Strict official stable GitHub APK metadata and redirect allowlist, size and optional SHA-256 digest, package/version/version-code and exact installed signer checks. Private APK storage and a narrowly scoped read-only installer URI.
- No persistent idle downloader, no automatic installation, no cellular download unless selected explicitly. Existing 188 utilities and update notification schedule preserved.


### Tebza Toolbox 0.2.14 — Smart Select
- New independent **Smart Select / Select Text** tool (189 searchable items), including its own icon, native shortcut, deep link and optional launcher alias. Refresh EdgeSwitch app shortcuts after updating. Open it from the current app with EdgeSwitch, not by switching away to the Toolbox home.
- Android 11+ one-shot screenshot through the explicitly enabled **Toolbox Smart Select (optional)** Accessibility service; Android 14+ window-specific screenshot. It never observes screen events or reads accessibility node text. It checks visible password/sensitive bounds and excludes them when screenshot geometry allows. Android refuses secure screens; no root or Shizuku screenshot bypass. Android system screen sharing is an explicit one-shot fallback, including Android versions below 11; it uses Android's consent and capture protection. Do not select private or password material when using screen sharing.
- A native crop workspace with drag selection, four resize handles and move/resize; copy image (URI expires after five minutes), save PNG through Android's document picker, share the selected region, and offline English OCR using the existing bundled Tesseract library. OCR reads only the crop, with editable text / Copy / Share / Save text. Recognition is not guaranteed accurate; review the result.
- No continual screenshot, hidden background processing or screen data upload; the accessibility service subscribes to zero events. Screen sharing stops before review; all image/session resources are released on close or background departure (explicit share/file picker may temporarily retain the selection). No freezer exemption. EdgeSwitch can restore an explicitly consented service on verified thaw/selected enable action; Android controls initial permission. Device-specific behavior must be tested.
- EdgeSwitch exact-rule integration (when its corresponding release is installed and configured): once you have authorized the Toolbox Smart Select service in Android, select that service in Accessibility Keep Alive, enable **Revoke when actually frozen** and **Restore only through matching exact rules**, then add an **Enable accessibility** action scoped to publisher shortcut ID `select_text_on_screen`. The matching shortcut may restore the prior authorization after thaw; other Toolbox shortcuts must not restore it. Do not select a permanent freezer exception. The Android service label is **Toolbox Smart Select (optional)**. If the service is intentionally disabled, reauthorize in Android rather than overriding that decision.

- **Result screenshot protection:** Smart Select protects its own preview and text-result windows by default. Toggle **Allow screenshots of results** to opt in to screenshots of Smart Select itself. This setting persists; it never clears Android screen protection of any other app. Secure or DRM-protected source windows remain unavailable/blank even with the toggle on.


### Tebza Toolbox 0.2.15 — Smart Select reconnection
- Bounded, user-initiated window discovery after service reconnection: wait up to 3 seconds for a stable visible source, briefly request window inventory changes without reading event contents, clear only the local accessibility window cache when supported, confirm window ID, package and bounds before and after one screenshot, and stop after 5.5 seconds. No background screen monitoring or automatic regrant.
- No changes to the 189 utility routes, offline OCR, image cropping, capture authorization, user-owned result protection settings or secure app restrictions.
- EdgeSwitch must use the corrected independent launch gateway to retain the original visible source task.


### Tebza Toolbox 0.2.16 — Live Smart Select
- No full-screen screenshot preview before selection. A temporary transparent Accessibility overlay leaves the original application visible and running. Compact floating controls let you draw and adjust a rectangle, oval or arbitrary closed freehand lasso.
- Capture Image takes one authorized screenshot only after the user confirms, retaining only the chosen region. PNG pixels outside an oval/lasso are transparent. Copy, share or save the selected region.
- Select Text on Android 14+ uses the actual visible accessibility text and character bounds where provided by the app, after the original window passes Android capture protection. If the source does not expose precise text, or on older Android, the selected region can be read with offline English OCR instead; it is explicitly marked as fallback. Password and sensitive fields are excluded; protected apps are not bypassed.
- The overlay closes on source-window changes, screen-off, timeout, revocation, cancellation or normal freezing. No persistent monitoring or screen storage. Explicit Android screen-sharing fallback now draws the region before requesting platform consent.
- Result screenshot protection is still opt-in per prior preference; own protection does not override another app. The 189 searchable utility routes and updater remain unchanged.


### Tebza Toolbox 0.2.17 — Direct live text selection
- Tap Text on the live overlay to select actual accessible characters and words on the original visible screen. Tap a word, drag the two selection handles to extend or shorten the highlight, and Copy or Share directly from the overlay. No OCR or extraction-result dialog for native text. Whole visible text blocks are marked as such where the app exposes no character locations.
- Native text mode is Android 14+ and requires an Android protected-window eligibility check; the temporary check frame is discarded without a preview or storage. Password/sensitive nodes and protected source windows are excluded. Ordinary changes in unrelated visible regions do not discard handles. If the original window changes, the selector closes; if text in the same window may have changed, explicit Copy/Share revalidates the selected characters and their bounds under Android capture protection and refuses stale selections.
- When native text is unavailable, the separate region/OCR option stays explicitly labelled. Image rectangle, oval and arbitrary lasso, transparent PNG masks, own result protection, screen-off cancel and explicit projection fallback from 0.2.16 are retained. 0.2.15 and 0.2.16 were verification-only intermediate candidates, not public releases.
