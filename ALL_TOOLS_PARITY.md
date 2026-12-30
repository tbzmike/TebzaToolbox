# All Tools functionality audit (28 December 2026)
Sources: the developer’s current Google Play description (https://play.google.com/store/apps/details?id=com.pradhyu.alltoolseveryutility) and public service catalog (https://alltools.link/). This is a functional comparison against Tebza Toolbox 0.2.7 code, with the two urgent additions/fixes in 0.2.8. The listing advertises over 70 utilities but does not enumerate every Android feature. We do not count arithmetic sub-tools as evidence of matching a specialist utility or infer functionality not published by the developer. No proprietary code or assets were used.

| Publicly described area | Existing real functionality | Missing or materially partial |
|---|---|---|
| Photo and audio editing | Photo crop-free preview, rotate, brightness/mono; local audio trim to WAV and playback. | Full visual photo editing (crop, adjustments, etc.) and fuller multitrack/audio workflow. |
| Office editors | Local plain-text drafts and basic ODT/ODS/ODP export. | Import/edit actual DOCX, XLSX and PPTX files, spreadsheet cell types/formulas and rich document/layout editing. |
| PDF | Existing merge/extract and document-scan PDF export. | Annotation, reorder/visual page editing, import scans/images into a multi-page workflow. |
| Local communications | Real WebRTC file transfer, camera feed, walkie-talkie, calls and approximate music group on a trusted local network; Bluetooth classic SPP with manually specified device address; Samsung TV IR codes. | Easier QR/local discovery and secure pairing, reconnect and tighter synchronization, broader Bluetooth device control; use Tebza IR for a broader tested remote database. |
| Measurements | Compass, spirit level and inclinometer, gravity/acceleration, protractor and ruler with manual calibration, magnetic field, vibration, ambient light, pressure, relative altitude and tap RPM use actual available sensors. | Absolute altitude from reliable GPS/sea-level source, a true automatic optical RPM tool, calibrated physical measurements. |
| Horizontal length | The old distance/height tools were manual angle calculators, NOT live camera measurement. | 0.2.8 adds a separately launchable rear-camera crosshair and native tilt reading, with measured camera height and a level-ground distance estimate. This is not full AR or arbitrary endpoint measurement. |
| Navigation | GPS speed and location, actual path tracking, CSV route data, GPS-stamped camera; fixes for paused segments. | Speedometer traveled distance, background trip recording only if explicitly enabled with visible notification, optional persisted route history/address lookup (offline extent limited). |
| Network utilities | Current device traffic, Wi-Fi/cellular readings. | Actual active download/upload speed test and Bluetooth signal strength; the latter depends on Android access and hardware. |
| Camera | Actual camera preview, magnifier, ASCII, GPS, night brightness, motion detector, QR scanning, OCR (English model), mirror and color analysis. | 0.2.8 corrects scanner viewport and geometry/enhancement. A gallery import and multipage document session are still separate future work. Full barcode decoding/generation (beyond QR), more OCR languages, low-light device tuning. |
| Audio | Sound level in dBFS (not calibrated dB SPL), microphone monitoring, tone and metronome, music/recording, system speech APIs. | Calibrated/validated SPL and speech offline support depends on actual device/voice provider; no claims of universal capability. |
| Everyday | Calculator, dates, checklist, notes, timer/stopwatch, random/counter, Morse, paint/scribble, QR, BMI and separate calendar reminder. | Billing/invoice workflow and barcode formats. |
| Screen / safety | Screen recording uses Android's explicit media projection prompt; encrypted file copy with local passphrase. | Screen recording audio, multi-file management. |
| Health | Dedicated heart-rate sensor, actual step count, BMI. | Estimated walked distance/calories, optical pulse measurement requires separately validated hardware/software and clear non-medical caveats. |

Prioritized follow-ons: (1) proper multi-page scanner and gallery import plus visual PDF annotation; (2) real billing/invoice and barcode tools; (3) actual office format editing/import/export; (4) active network speed test and Bluetooth signal; (5) GPS trip distance/history with opt-in foreground recording; (6) photo/audio editors and practical peer pairing improvements. All must be independently usable and tested, not aliases. Physical accuracy cannot be certified from simulated or emulator inputs.


## 0.2.9 follow-up
Implemented a bounded local batch document scanner with gallery imports; non-destructive touch photo crop and image adjustment; PDF page order, deletion, rotation and text stamps/page numbering; stereo/mono audio trim, fades, gain and peak normalization; and foreground speedometer trip statistics. Office OOXML editing, real barcode support, billing, active network tests, Bluetooth RSSI and richer peer pairing still require separate work. No complete parity claim.

## 0.2.10 refinement
Higher-resolution border refinement, local lighting/crease suppression, optional conservative text curvature correction and OCR from corrected scans; local gallery OCR and QR imports, paint undo/redo/eraser and step-distance estimates. Full barcode, Office OOXML, PDF freehand annotation, billing and physical hardware calibration remain separate gaps.

### 0.2.11 scope refinement
The app's actual Everyday category contains 31 calculation tools, distinct from Daily (timers, notes, drawing, etc.). All 31 now have dedicated offline workbenches. The File Transfer utility uses system share recipients, native streamed local browser downloads, incoming share review, and a direct peer protocol. The system's Quick Share and other recipient apps retain their own compatibility, limits and device UI. This is not a claim of parity with every independent Android transfer application.

### 0.2.12 candidate refinements
Adds actual visual freehand, highlight, box and text marks to copied PDF pages, daily local workspaces, reference angle calibration and improved scanner crop/review controls. PDF marks are flattened into a copy; no redaction or editable native annotation object claim. Office format editing, real barcode spectrum, billing and physical sensor accuracy are still separate work.
