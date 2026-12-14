# Bracket · Phase 5: native images

The renderer supports [HXML images](https://hyperview.org/docs/reference_image)
from app resources and base64 data URIs. It uses ImageIO and SwiftUI on iOS,
BitmapFactory and Compose on Android. See [compatibility](COMPATIBILITY.md#hxml)
for dimensions, formats and size limits. Remote image URLs are outside this subset.

## Device results · 14 December 2026

Base `d206713` with Phase 5 changes. SwiftUI ran on Revyl and Compose on
Asimov's Android emulator.

| Case | Result on both platforms |
| --- | --- |
| [Reading list](examples/offline/reading.hxml) | All three bundled illustrations appeared beside the correct books. Tapping the Solaris cover revealed 1961. Hiding it kept the two-line note, Finished status and sharing selection. |
| [Book club](examples/plain/shelf.templ) | Choosing Solaris replaced the Kindred illustration, title and author together. The data URIs in both server responses decoded to the original PNG files. The iOS request capture showed only document requests. |
| Changing sources | With the same installed apps, served a JPEG for Kindred and malformed base64 for Solaris. The JPEG rendered. Switching to Solaris left the cover frame empty, removed the previous image and kept the title and controls visible. Restored the PNG responses. |

The standalone SwiftPM reader ran without a tunnel and captured no requests.
The standalone Maven reader ran in airplane mode with no default network.
Its APK contained the original HXML and three byte-identical cover files.

| Platform | Bundled images | Inline image |
| --- | --- | --- |
| SwiftUI | <img src="assets/phase-5/reading-ios.png" width="260" alt="Three covers and the publication year for Solaris"> | <img src="assets/phase-5/club-ios.png" width="260" alt="Solaris in the SwiftUI featured book card"> |
| Compose | <img src="assets/phase-5/reading-android.png" width="260" alt="Bundled covers in airplane mode"> | <img src="assets/phase-5/club-android.png" width="260" alt="Solaris in the Compose featured book card"> |

Revyl iOS builds: Reading list `99bf2e3d-6791-4d50-93ad-880f01f88b5d`,
Book club `2dffc85d-3cf6-421f-ba49-cb3b33e084e3`. Android `assembleDebug`
and `lintDebug` and Go build, tests and vet passed.
