# GhostChat Native Android (conversion starter)

Native Kotlin + Jetpack Compose Android Studio project, no WebView.

## Target stack
- minSdk 26 / Android 8
- targetSdk 35 / Android 15
- AGP 8.7.3, Kotlin 2.0.21, Java 17
- Compose Material 3, MVVM, StateFlow, coroutines
- OkHttp + Gson for existing Cloudflare room API
- WebRTC Android SDK / DataChannel foundation

## Import
1. Extract the ZIP.
2. Open `GhostChat-Android` in Android Studio.
3. Use JDK 17.
4. Allow Gradle sync and dependency downloads.
5. Deploy the backend (`backend-reference/cloudflare-worker/README.md`) and set `GHOSTCHAT_BASE_URL` in `gradle.properties`.
6. Build and run on Android 8+.

## Current conversion milestone
This is the first native project foundation:
- Native Compose home/create/join/chat UI
- Cloudflare room create and lookup calls
- In-memory session message model
- FLAG_SECURE screen protection
- Native WebRTC peer/DataChannel wrapper foundation
- Native Android project structure and Gradle configuration

## Not yet production-complete
The uploaded web app uses simple-peer / PeerJS signaling plus Cloudflare HTTP signaling endpoints. The native WebRTC implementation still needs a complete protocol adapter that maps:
- browser/PeerJS-compatible room discovery and peer IDs
- SDP offer/answer payloads
- ICE candidate exchange and polling
- DataChannel opening and reconnect handling
- existing GhostChat message JSON and file-chunk protocol

The Send button stays disabled until a peer connection exists, which is not implemented yet. Do not deploy this starter as a finished secure messenger until signaling, remote message transport, file transfer, expiry cleanup, and interoperability tests are implemented.

## File transfer target
Preserve the existing 10 MB maximum and 16 KB payload chunk design. Prefer binary DataChannel chunks in a production implementation; Base64 is retained only for protocol compatibility because it increases size and memory pressure. Add receiver-side limits, chunk ordering validation, timeout cleanup, and DataChannel backpressure.

## Privacy
No Room/SQLite message history is included. App state is temporary. Android FLAG_SECURE is enabled. WebRTC transport encryption does not by itself verify peer identity; fingerprint verification and protocol review are still required.

## APK without Android Studio
On GitHub: Actions → Build APK → Run workflow → enter the backend URL → download the artifact.
